package ru.bpm140.rattlecomputing.blockentities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.network.PacketDistributor;
import ru.bpm140.rattlecomputing.Rattlecomputing;
import ru.bpm140.rattlecomputing.blocks.RackLayout;
import ru.bpm140.rattlecomputing.items.CartridgeItem;
import ru.bpm140.rattlecomputing.items.McuModuleItem;
import ru.bpm140.rattlecomputing.items.MemoryModuleItem;
import ru.bpm140.rattlecomputing.items.RackModuleItem;
import ru.bpm140.rattlecomputing.menus.McuBlockMenu;
import ru.bpm140.rattlecomputing.network.packets.CPUStatePacket;
import ru.bpm140.rattlecomputing.network.packets.TextScreenPacket;
import ru.bpm140.rattlecomputing.network.store.CPUClientStore;
import ru.bpm140.rattlecomputing.soc.AnsiTerminal;
import ru.bpm140.rattlecomputing.soc.CpuScheduler;
import ru.bpm140.rattlecomputing.soc.LSBusNetwork;
import ru.bpm140.rattlecomputing.soc.SystemOnChip;
import ru.bpm140.rottenmangal.CPUStatus;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Supplier;

public class RackBlockEntity extends BaseContainerBlockEntity {
    public static final int INVENTORY_SIZE = 1;
    public static final int EXPANSION_MEMORY_SIZE = 128 * 1024;

    public final SystemOnChip soc = new SystemOnChip();
    private final AnsiTerminal terminal = new AnsiTerminal();
    private boolean registered = false;
    private List<String> lastSentTerminal = List.of();
    private CPUStatus.CPUState lastSentState = null;
    private final AtomicBoolean sliceInProgress = new AtomicBoolean(false);
    private final Map<BlockPos, Integer> attachedBusAddresses = new HashMap<>();
    private boolean busDirty = true;
    private int busScanTicker = 0;
    private final NonNullList<ItemStack> modules =
            NonNullList.withSize(RackLayout.SLOT_COUNT, ItemStack.EMPTY);

    public final McuInventory inventory = new McuInventory(INVENTORY_SIZE) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();

            if (level == null || level.isClientSide) {
                return;
            }

            if (soc.cpu.getState() == CPUStatus.CPUState.RUNNING) {
                withPausedCpu(() -> {
                    soc.reset(true);
                    return null;
                });
            }
        }
    };

    public RackBlockEntity(BlockPos pos, BlockState blockState) {
        super(Rattlecomputing.RACK_BLOCK_ENTITY.get(), pos, blockState);
        soc.uartDevice.addListener(this::handleUartChar);

        Rattlecomputing.LOGGER.info(
                "CTOR hash={} pos={} level={} stack:",
                System.identityHashCode(this),
                pos,
                level,
                new Throwable("BlockEntity creation")
        );
    }

    public enum InsertResult {
        INSERTED,
        RACK_FULL,
        LIMIT_REACHED,
        CPU_RUNNING,
        INVALID
    }

    public static class McuInventory extends ItemStackHandler {
        public McuInventory(int size) {
            super(size);
        }

        public NonNullList<ItemStack> getStacks() {
            return stacks;
        }
    }

    public boolean hasMcuModule() {
        for (ItemStack stack : modules) {
            if (stack.getItem() instanceof McuModuleItem) {
                return true;
            }
        }
        return false;
    }

    public boolean isMcuRunning() {
        return hasMcuModule() && soc.cpu.getState() == CPUStatus.CPUState.RUNNING;
    }

    public boolean isModuleLockedByCpu(int slot) {
        ItemStack stack = getModule(slot);

        if (stack.getItem() instanceof RackModuleItem rackModule) {
            return !stack.isEmpty() && isMcuRunning() && rackModule.hotSwap;
        } else {
            return false;
        }
    }

    public InsertResult checkInsert(RackModuleItem module) {
        if (isMcuRunning() && !module.hotSwap) {
            return InsertResult.CPU_RUNNING;
        }

        if (countModules(module) >= module.maxInRack) {
            return InsertResult.LIMIT_REACHED;
        }

        if (findFreeSlot() == -1) {
            return InsertResult.RACK_FULL;
        }

        return InsertResult.INSERTED;
    }

    public InsertResult insertModule(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof RackModuleItem moduleItem)) {
            return InsertResult.INVALID;
        }

        InsertResult check = checkInsert(moduleItem);

        if (check != InsertResult.INSERTED) {
            return check;
        }

        boolean hadMcu = hasMcuModule();
        int oldRamCount = countMemoryModules();
        int slot = findFreeSlot();
        modules.set(slot, stack.copyWithCount(1));
        handleModulesChanged(hadMcu, oldRamCount);
        contentsChanged();
        return InsertResult.INSERTED;
    }

    public ItemStack removeModule(int slot) {
        if (slot < 0 || slot >= modules.size()) {
            return ItemStack.EMPTY;
        }

        ItemStack removed = modules.get(slot);

        if (removed.isEmpty()) {
            return ItemStack.EMPTY;
        }

        boolean hadMcu = hasMcuModule();
        int oldRamCount = countMemoryModules();
        modules.set(slot, ItemStack.EMPTY);
        handleModulesChanged(hadMcu, oldRamCount);
        contentsChanged();
        return removed;
    }

    public int findRemovalSlot(double localY) {
        int nearest = RackLayout.nearestSlot(localY);

        if (!modules.get(nearest).isEmpty()) {
            return nearest;
        }

        float pixelY = (float) (localY * 16.0);
        int bestSlot = -1;
        float bestDistance = Float.MAX_VALUE;

        for (int slot = 0; slot < modules.size(); slot++) {
            if (modules.get(slot).isEmpty()) {
                continue;
            }

            float distance = Math.abs(pixelY - RackLayout.slotCenterY(slot));

            if (distance < bestDistance) {
                bestDistance = distance;
                bestSlot = slot;
            }
        }

        return bestSlot;
    }

    public ItemStack getModule(int slot) {
        if (slot < 0 || slot >= modules.size()) {
            return ItemStack.EMPTY;
        }

        return modules.get(slot);
    }

    public List<ItemStack> getModules() {
        return Collections.unmodifiableList(modules);
    }

    public void dropContents(Level level) {
        for (int slot = 0; slot < modules.size(); slot++) {
            ItemStack stack = modules.get(slot);

            if (!stack.isEmpty()) {
                Containers.dropItemStack(
                        level,
                        worldPosition.getX() + 0.5,
                        worldPosition.getY() + 0.5,
                        worldPosition.getZ() + 0.5,
                        stack
                );
                modules.set(slot, ItemStack.EMPTY);
            }
        }

        dropCartridge(level);
        setChanged();
    }

    private int countModules(RackModuleItem module) {
        int count = 0;

        for (ItemStack stack : modules) {
            if (!stack.isEmpty() && stack.getItem().getClass() == module.getClass()) {
                count += stack.getCount();
            }
        }

        return count;
    }

    private int countMemoryModules() {
        int count = 0;

        for (ItemStack stack : modules) {
            if (stack.getItem() instanceof MemoryModuleItem) {
                count++;
            }
        }

        return count;
    }

    private int findFreeSlot() {
        for (int slot = 0; slot < modules.size(); slot++) {
            if (modules.get(slot).isEmpty()) {
                return slot;
            }
        }

        return -1;
    }

    private void handleModulesChanged(boolean hadMcu, int oldRamCount) {
        boolean hasMcu = hasMcuModule();
        int ramCount = countMemoryModules();

        if (hadMcu && !hasMcu) {
            onMcuRemoved();
        } else if (!hadMcu && hasMcu) {
            onMcuInserted();
        } else if (oldRamCount != ramCount) {
            soc.addAdditionalRAM(countMemoryModules() * EXPANSION_MEMORY_SIZE);
        }
    }

    private void onMcuInserted() {
        soc.addAdditionalRAM(countMemoryModules() * EXPANSION_MEMORY_SIZE);
        busDirty = true;

        if (level instanceof ServerLevel serverLevel) {
            ensureRegistered();
            LSBusNetwork.requestRescanFrom(serverLevel, worldPosition);
        }
    }

    private void onMcuRemoved() {
        unregister();

        if (level instanceof ServerLevel serverLevel) {
            withPausedCpu(() -> {
                soc.cpu.reset(true);
                soc.serializeNBTFile(serverLevel);
                return null;
            });
            detachBusDevices();
            dropCartridge(serverLevel);
            LSBusNetwork.requestRescanFrom(serverLevel, worldPosition);
        }
    }

    private void dropCartridge(Level level) {
        boolean changed = false;

        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);

            if (!stack.isEmpty()) {
                Containers.dropItemStack(
                        level,
                        worldPosition.getX() + 0.5,
                        worldPosition.getY() + 0.5,
                        worldPosition.getZ() + 0.5,
                        stack
                );
                inventory.getStacks().set(i, ItemStack.EMPTY);
                changed = true;
            }
        }

        if (changed) {
            setChanged();
        }
    }

    public void cleanupMcuOnBlockRemoval(ServerLevel serverLevel) {
        if (!hasMcuModule()) {
            return;
        }

        unregister();
        withPausedCpu(() -> {
            soc.serializeNBTFile(serverLevel);
            return null;
        });
        detachBusDevices();
        LSBusNetwork.requestRescanFrom(serverLevel, worldPosition);
    }

    public void ensureRegistered() {
        if (!registered) {
            registered = true;
            CpuScheduler.get().register(this);
        }
    }

    public void unregister() {
        if (registered) {
            registered = false;
            CpuScheduler.get().unregister(this);
        }
    }

    public boolean tryAcquireSliceWork() {
        return sliceInProgress.compareAndSet(false, true);
    }

    public void releaseSliceWork() {
        sliceInProgress.set(false);
    }

    public void runSlice(long sliceNanos, long targetHz) {
        long sliceStart = System.nanoTime();
        long cycleQuota = Math.max(1, targetHz * sliceNanos / 1_000_000_000L);
        int steps = 0;
        boolean changed = false;

        if (soc.consumeResetRequested()) {
            terminal.reset();
            soc.uartDevice.clear();
            soc.markCpuStateChanged();
            changed = true;
        }

        CPUStatus.CPUState before = soc.cpu.getState();
        if (before == CPUStatus.CPUState.RUNNING) {
            while (soc.cpu.getState() == CPUStatus.CPUState.RUNNING
                    && steps < cycleQuota
                    && (System.nanoTime() - sliceStart) < sliceNanos) {
                soc.cpu.step();
                steps++;
                changed = true;
            }
        }
        if (soc.cpu.getState() != before) {
            soc.markCpuStateChanged();
            changed = true;
        }

        if (changed) {
            soc.publishPeripherals(terminal.getLines(), soc.cpu.getState());
        }
    }

    public <T> T withPausedCpu(Supplier<T> action) {
        while (!tryAcquireSliceWork()) {
            LockSupport.parkNanos(200_000L);
        }
        try {
            return action.get();
        } finally {
            releaseSliceWork();
        }
    }

    @Override
    public int getContainerSize() {
        return INVENTORY_SIZE;
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.rattlecomputing.mcu");
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return inventory.getStacks();
    }

    @Override
    protected void setItems(NonNullList<ItemStack> items) {
        NonNullList<ItemStack> stacks = inventory.getStacks();
        for (int i = 0; i < stacks.size(); i++) {
            stacks.set(i, i < items.size() ? items.get(i) : ItemStack.EMPTY);
        }
    }

    @Override
    public void clearContent() {
        NonNullList<ItemStack> stacks = inventory.getStacks();
        for (int i = 0; i < stacks.size(); i++) {
            stacks.set(i, ItemStack.EMPTY);
        }
        setChanged();
    }

    @Override
    protected AbstractContainerMenu createMenu(int id, Inventory playerInventory) {
        return new McuBlockMenu(id, playerInventory, this);
    }

    public void tick() {
        if (level == null || level.isClientSide) {
            return;
        }

        if (!hasMcuModule()) {
            if (registered) {
                unregister();
            }
            return;
        }

        ensureRegistered();
        busScanTicker += 1;

        if (busDirty || busScanTicker >= 20) {
            busDirty = false;
            busScanTicker = 0;
            refreshBus();
        }

        if (soc.uartDevice.flush()) {
            soc.publishPeripherals(terminal.getLines(), soc.cpu.getState());
        }

        var snap = soc.drainPeripherals();
        if (snap == null) {
            return;
        }

        boolean dirty = false;

        if (soc.consumeCpuStateChanged() || snap.state() != lastSentState) {
            lastSentState = snap.state();
            dirty = true;
            PacketDistributor.sendToPlayersTrackingChunk(
                    (ServerLevel) getLevel(),
                    new ChunkPos(getBlockPos()),
                    new CPUStatePacket(getBlockPos(), snap.state())
            );
        }

        if (!snap.terminal().equals(lastSentTerminal)) {
            lastSentTerminal = snap.terminal();
            dirty = true;
            PacketDistributor.sendToPlayersTrackingChunk(
                    (ServerLevel) getLevel(),
                    new ChunkPos(getBlockPos()),
                    new TextScreenPacket(getBlockPos(), snap.terminal())
            );
        }

        if (dirty) {
            setChanged();
        }
    }

    public void requestBusRescan() {
        busDirty = true;
    }

    public void detachBusDevices() {
        for (Map.Entry<BlockPos, Integer> entry : attachedBusAddresses.entrySet()) {
            if (level != null && level.getBlockEntity(entry.getKey()) instanceof LSBusBlockEntity module) {
                soc.cpu.lsbus.detach(entry.getValue(), module.getDevice());
                module.clearController(this);
            } else {
                soc.cpu.lsbus.detach(entry.getValue());
            }
        }

        attachedBusAddresses.clear();
    }

    private void refreshBus() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        Map<BlockPos, LSBusBlockEntity> found = LSBusNetwork.collectDevices(serverLevel, getBlockPos());

        var attachedIterator = attachedBusAddresses.entrySet().iterator();

        while (attachedIterator.hasNext()) {
            var attached = attachedIterator.next();
            LSBusBlockEntity module = found.get(attached.getKey());

            if (module == null) {
                soc.cpu.lsbus.detach(attached.getValue());
                attachedIterator.remove();
            } else if (module.getBusAddress() != attached.getValue()) {
                soc.cpu.lsbus.detach(attached.getValue(), module.getDevice());
                module.clearController(this);
                attachedIterator.remove();
            }
        }

        for (Map.Entry<BlockPos, LSBusBlockEntity> entry : found.entrySet()) {
            if (attachedBusAddresses.containsKey(entry.getKey())) {
                continue;
            }

            LSBusBlockEntity module = entry.getValue();

            if (!module.isAddressSet()) {
                module.assignFreeAddress(this);
            }

            int address = module.getBusAddress();

            if (soc.cpu.lsbus.attach(address, module.getDevice())) {
                attachedBusAddresses.put(entry.getKey(), address);
                module.setController(this);
            } else {
                Rattlecomputing.LOGGER.warn("Bus address {} is already in use at {}", address, entry.getKey());
            }
        }
    }

    private void handleUartChar(char c) {
        terminal.write(c);
    }

    public void toggleSoc(ServerPlayer interactionPlayer) {
        if (soc.cpu.getState() == CPUStatus.CPUState.RUNNING) {
            soc.reset(true);
            return;
        }

        ItemStack cartridgeStack = inventory.getStackInSlot(0);
        var firmware = CartridgeItem.getFirmwarePath(cartridgeStack);

        if (firmware != null) {
            var path = Path.of(firmware);

            if (!Files.exists(path)) {
                interactionPlayer.sendSystemMessage(
                        Component.literal("Unable to start CPU: Firmware path is not found"));
                return;
            }

            try {
                soc.toggle(path);
            } catch (Exception e ) {
                interactionPlayer.sendSystemMessage(Component.literal("Failed to start CPU: " + e.getMessage()));
            }
        } else {
            interactionPlayer.sendSystemMessage(
                    Component.literal("Unable to start CPU: No firmware cartridge inserted"));
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();

        Level level = getLevel();

        if (level instanceof ServerLevel serverLevel) {
            soc.addAdditionalRAM(countMemoryModules() * EXPANSION_MEMORY_SIZE);
            soc.deserializeNBTFile(serverLevel);

            if (!hasMcuModule()) {
                soc.cpu.reset(true);
            }

            requestBusRescan();
        }
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();

        Level level = getLevel();

        if (level instanceof ServerLevel serverLevel && hasMcuModule()) {
            unregister();

            withPausedCpu(() -> {
                soc.serializeNBTFile(serverLevel);
                return null;
            });
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);

        if (tag.contains("modules")) {
            loadModules(tag, provider);
        }

        if (tag.contains("cpustate")) {
            soc.deserializeNBT(provider, tag.getCompound("cpustate"));
        }

        if (tag.contains("inv")) {
            inventory.deserializeNBT(provider, tag.getCompound("inv"));
        }

        if (tag.contains("terminal")) {
            var term = tag.getCompound("terminal");
            List<String> rows = new ArrayList<>();
            for (int i = 0; i < AnsiTerminal.ROWS; i++) {
                rows.add(term.contains("l" + i) ? term.getString("l" + i) : "");
            }
            terminal.setScreen(rows);
            if (term.contains("cursor_row") && term.contains("cursor_col")) {
                terminal.setCursor(term.getInt("cursor_row"), term.getInt("cursor_col"));
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        saveModules(tag, provider);
        tag.put("inv", inventory.serializeNBT(provider));

        var cpuTag = withPausedCpu(() -> soc.serializeNBT(provider));
        tag.put("cpustate", cpuTag);

        var term = new CompoundTag();
        var terminalLines = terminal.getLines();
        for (int i = 0; i < terminalLines.size(); i++) {
            term.putString("l" + i, terminalLines.get(i));
        }
        term.putInt("cursor_row", terminal.getCursorRow());
        term.putInt("cursor_col", terminal.getCursorCol());
        tag.put("terminal", term);
    }

    private void saveModules(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag list = new ListTag();

        for (ItemStack stack : modules) {
            list.add(stack.saveOptional(provider));
        }

        tag.put("modules", list);
    }

    private void loadModules(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag list = tag.getList("modules", Tag.TAG_COMPOUND);

        for (int slot = 0; slot < modules.size(); slot++) {
            modules.set(slot, slot < list.size()
                    ? ItemStack.parseOptional(provider, list.getCompound(slot))
                    : ItemStack.EMPTY);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider provider) {
        CompoundTag tag = new CompoundTag();
        tag.put("cpustate", soc.serializeUpdateTag(provider));

        var term = new CompoundTag();
        for (int i = 0; i < terminal.getLines().size(); i++) {
            term.putString("l" + i, terminal.getLines().get(i));
        }
        tag.put("terminal", term);
        saveModules(tag, provider);
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider provider) {
        if (level == null || level.isClientSide) {
            if (tag.contains("modules")) {
                loadModules(tag, provider);
            }

            if (tag.contains("cpustate")) {
                var cpuTag = tag.getCompound("cpustate");
                var state = CPUStatus.CPUState.values()[cpuTag.getByte("state")];
                List<String> terminal = new ArrayList<>();
                if (tag.contains("terminal")) {
                    var term = tag.getCompound("terminal");
                    for (int i = 0; term.contains("l" + i); i++) {
                        terminal.add(term.getString("l" + i));
                    }
                }
                byte[] fb = cpuTag.getByteArray("framebuffer");
                CPUClientStore.applyFull(getBlockPos(), new CPUClientStore.CpuSnapshot(state, terminal, fb));
            }
        }
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    private void contentsChanged() {
        setChanged();

        if (level != null && !level.isClientSide) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_ALL);
        }
    }
}

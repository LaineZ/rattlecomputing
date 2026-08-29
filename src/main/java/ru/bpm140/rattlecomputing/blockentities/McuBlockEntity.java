package ru.bpm140.rattlecomputing.blockentities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.network.PacketDistributor;
import ru.bpm140.rattlecomputing.Rattlecomputing;
import ru.bpm140.rattlecomputing.items.CartridgeItem;
import ru.bpm140.rattlecomputing.menus.McuBlockMenu;
import ru.bpm140.rattlecomputing.network.store.CPUClientStore;
import ru.bpm140.rattlecomputing.network.packets.CPUStatePacket;
import ru.bpm140.rattlecomputing.network.packets.TextScreenPacket;
import ru.bpm140.rattlecomputing.soc.AnsiTerminal;
import ru.bpm140.rattlecomputing.soc.CpuScheduler;
import ru.bpm140.rattlecomputing.soc.SystemOnChip;
import ru.bpm140.rottenmangal.CPUStatus;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Supplier;

public class McuBlockEntity extends BaseContainerBlockEntity {
    public static final int INVENTORY_SIZE = 1;
    private NonNullList<ItemStack> items = NonNullList.withSize(INVENTORY_SIZE, ItemStack.EMPTY);
    public SystemOnChip soc = new SystemOnChip();
    private final AnsiTerminal terminal = new AnsiTerminal();
    private boolean registered = false;
    private List<String> lastSentTerminal = List.of();
    private final AtomicBoolean sliceInProgress = new AtomicBoolean(false);

    public final ItemStackHandler inventory = new ItemStackHandler(1) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };


    public McuBlockEntity(BlockPos pos, BlockState blockState) {
        super(Rattlecomputing.MCU_BLOCK_ENTITY.get(), pos, blockState);
        soc.cpu.uartDevice.addListener(this::handleUartChar);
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
        return items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> items) {
        this.items = items;
    }

    @Override
    protected AbstractContainerMenu createMenu(int id, Inventory playerInventory) {
        return new McuBlockMenu(id, playerInventory, this);
    }

    public void tick() {
        if (level == null || level.isClientSide) return;
        ensureRegistered();

        var snap = soc.drainPeripherals();
        if (snap == null) return;

        boolean dirty = false;

        if (soc.consumeCpuStateChanged()) {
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
            soc.deserializeNBTFile(serverLevel);
        }
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();

        Level level = getLevel();

        if (level instanceof ServerLevel serverLevel) {
            withPausedCpu(() -> {
                soc.serializeNBTFile(serverLevel);
                return null;
            });

            unregister();
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);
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

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider provider) {
        CompoundTag tag = new CompoundTag();
        tag.put("cpustate", soc.serializeUpdateTag(provider));
        var term = new CompoundTag();
        for (int i = 0; i < terminal.getLines().size(); i++) {
            term.putString("l" + i, terminal.getLines().get(i));
        }
        tag.put("terminal", term);
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider provider) {
        if (level == null || level.isClientSide) {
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
}

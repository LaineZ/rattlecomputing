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
import ru.bpm140.rattlecomputing.Config;
import ru.bpm140.rattlecomputing.Rattlecomputing;
import ru.bpm140.rattlecomputing.items.CartridgeItem;
import ru.bpm140.rattlecomputing.menus.McuBlockMenu;
import ru.bpm140.rattlecomputing.network.store.CPUClientStore;
import ru.bpm140.rattlecomputing.network.packets.CPUStatePacket;
import ru.bpm140.rattlecomputing.network.packets.TextScreenPacket;
import ru.bpm140.rattlecomputing.soc.SystemOnChip;
import ru.bpm140.rottenmangal.CPUStatus;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class McuBlockEntity extends BaseContainerBlockEntity {
    public static final int INVENTORY_SIZE = 1;
    private NonNullList<ItemStack> items = NonNullList.withSize(INVENTORY_SIZE, ItemStack.EMPTY);
    public SystemOnChip soc = new SystemOnChip();
    private List<String> terminalLines = new ArrayList<>();
    private StringBuilder currentLine = new StringBuilder();
    private boolean terminalDirty = false;

    private static final int MAX_ROWS = 6;
    private static final int MAX_COLS = 11;

    public final ItemStackHandler inventory = new ItemStackHandler(1) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };


    public McuBlockEntity(BlockPos pos, BlockState blockState) {
        super(Rattlecomputing.MCU_BLOCK_ENTITY.get(), pos, blockState);
        soc.cpu.addListener(this::handleUartChar);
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

        if (soc.consumeResetRequested()) {
            terminalLines.clear();
            currentLine.setLength(0);
            terminalDirty = true;
        }

        soc.tick(Config.stepsPerTick);

        boolean dirty = false;

        if (soc.isCpuStateChanged()) {
            dirty = true;
            PacketDistributor.sendToPlayersTrackingChunk(
                    (ServerLevel) getLevel(),
                    new ChunkPos(getBlockPos()),
                    new CPUStatePacket(getBlockPos(), soc.cpu.getState())
            );
        }

        if (terminalDirty) {
            terminalDirty = false;
            dirty = true;
            PacketDistributor.sendToPlayersTrackingChunk(
                    (ServerLevel) getLevel(),
                    new ChunkPos(getBlockPos()),
                    new TextScreenPacket(getBlockPos(), List.copyOf(terminalLines))
            );
        }

        if (dirty) {
            setChanged();
        }
    }

    private void handleUartChar(char c) {
        if (c == '\n' || c == '\r') {
            if (currentLine.length() > 0) {
                terminalLines.add(currentLine.toString());
                currentLine.setLength(0);
                if (terminalLines.size() > MAX_ROWS) {
                    terminalLines.remove(0);
                }
                terminalDirty = true;
            }
        } else if (c == '\b' || c == 127) {
            if (currentLine.length() > 0) {
                currentLine.deleteCharAt(currentLine.length() - 1);
            }
        } else if (c >= 32 && c < 127) { // printable characters
            currentLine.append(c);
            if (currentLine.length() > MAX_COLS) {
                currentLine.deleteCharAt(0);
            }
            terminalDirty = true;
        }
    }

    public void toggleSoc(ServerPlayer interactionPlayer) {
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
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);
        if (tag.contains("cpustate")) {
            soc.deserializeNBT(provider, tag.getCompound("cpustate"));

            Level level = getLevel();

            if (level instanceof ServerLevel serverLevel) {
                soc.deserializeNBTFile(serverLevel);
            }

        }

        if (tag.contains("inv")) {
            inventory.deserializeNBT(provider, tag.getCompound("inv"));
        }

        if (tag.contains("terminal")) {
            var term = tag.getCompound("terminal");
            terminalLines.clear();
            for (int i = 0; term.contains("l" + i); i++) {
                terminalLines.add(term.getString("l" + i));
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        Level level = getLevel();

        if (level instanceof ServerLevel serverLevel) {
            soc.serializeNBTFile(serverLevel);
        }

        super.saveAdditional(tag, provider);
        tag.put("inv", inventory.serializeNBT(provider));
        tag.put("cpustate", soc.serializeNBT(provider));

        var term = new CompoundTag();
        for (int i = 0; i < terminalLines.size(); i++) {
            term.putString("l" + i, terminalLines.get(i));
        }
        tag.put("terminal", term);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider provider) {
        CompoundTag tag = new CompoundTag();
        tag.put("cpustate", soc.serializeUpdateTag(provider));
        var term = new CompoundTag();
        for (int i = 0; i < terminalLines.size(); i++) {
            term.putString("l" + i, terminalLines.get(i));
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

package ru.bpm140.rattlecomputing.blockentities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;
import ru.bpm140.rattlecomputing.Rattlecomputing;
import ru.bpm140.rattlecomputing.network.packets.TextScreenPacket;
import ru.bpm140.rattlecomputing.network.store.CPUClientStore;
import ru.bpm140.rattlecomputing.soc.TerminalEmulator;
import ru.bpm140.rottenmangal.lsbus.LSDevice;
import ru.bpm140.rottenmangal.lsbus.devices.UartDevice;

import java.util.ArrayList;
import java.util.List;

public class TerminalBlockEntity extends LSBusBlockEntity {
    public static final int BUS_TYPE = UartDevice.BUS_TYPE;

    private final UartDevice device = new TerminalUartDevice();
    private final TerminalEmulator terminal = new TerminalEmulator();
    private volatile boolean terminalResetPending = false;
    private boolean terminalDirty = true;
    private List<String> lastSentTerminal = List.of();

    public TerminalBlockEntity(BlockPos pos, BlockState blockState) {
        super(Rattlecomputing.TERMINAL_BLOCK_ENTITY.get(), pos, blockState);
        device.addListener(terminal::write);
    }

    @Override
    public int getBusType() {
        return BUS_TYPE;
    }

    @Override
    public LSDevice getDevice() {
        return device;
    }

    public List<String> getTerminalLines() {
        return terminal.getLines();
    }

    public void tick() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        if (terminalResetPending) {
            terminalResetPending = false;
            terminal.reset();
            terminalDirty = true;
            setChanged();
        }

        if (device.flush()) {
            terminalDirty = true;
        }

        if (!terminalDirty) {
            return;
        }

        terminalDirty = false;

        List<String> lines = terminal.getLines();

        if (lines.equals(lastSentTerminal)) {
            return;
        }

        lastSentTerminal = List.copyOf(lines);
        setChanged();
        PacketDistributor.sendToPlayersTrackingChunk(
                serverLevel,
                new ChunkPos(getBlockPos()),
                new TextScreenPacket(getBlockPos(), lines)
        );
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);

        if (tag.contains("terminal")) {
            var term = tag.getCompound("terminal");
            List<String> rows = new ArrayList<>();

            for (int i = 0; i < TerminalEmulator.ROWS; i++) {
                rows.add(term.contains("l" + i) ? term.getString("l" + i) : "");
            }

            terminal.setScreen(rows);

            if (term.contains("cursor_row") && term.contains("cursor_col")) {
                terminal.setCursor(term.getInt("cursor_row"), term.getInt("cursor_col"));
            }
        } else {
            this.terminalResetPending = true;
        }

        terminalDirty = true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        saveTerminal(tag);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider provider) {
        CompoundTag tag = super.getUpdateTag(provider);
        saveTerminal(tag);
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider provider) {
        if (level == null || !level.isClientSide || !tag.contains("terminal")) {
            return;
        }

        var term = tag.getCompound("terminal");
        List<String> rows = new ArrayList<>();

        for (int i = 0; i < TerminalEmulator.ROWS; i++) {
            rows.add(term.contains("l" + i) ? term.getString("l" + i) : "");
        }

        CPUClientStore.applyTerminal(getBlockPos(), rows);
    }

    private void saveTerminal(CompoundTag tag) {
        var term = new CompoundTag();
        var lines = terminal.getLines();

        for (int i = 0; i < lines.size(); i++) {
            term.putString("l" + i, lines.get(i));
        }

        term.putInt("cursor_row", terminal.getCursorRow());
        term.putInt("cursor_col", terminal.getCursorCol());
        tag.put("terminal", term);
    }

    private final class TerminalUartDevice extends UartDevice {
        @Override
        public void reset() {
            super.reset();
            terminalResetPending = true;
        }
    }
}

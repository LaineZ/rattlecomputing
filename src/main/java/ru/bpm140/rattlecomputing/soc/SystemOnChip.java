package ru.bpm140.rattlecomputing.soc;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.util.INBTSerializable;
import ru.bpm140.rottenmangal.*;
import ru.bpm140.rottenmangal.devices.FramebufferDevice;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

public class SystemOnChip implements INBTSerializable<CompoundTag> {
    public final CPU cpu = new CPU();
    public final Bus bus = new Bus();
    public final FramebufferDevice internalFramebuffer = new FramebufferDevice(40, 34);
    private boolean resetRequested = false;
    private UUID uuid = UUID.randomUUID();

    // Thread-safe mailbox: worker threads publish peripheral output here, the server main thread drains it once per game tick (the 20 TPS boundary).
    private final Object peripheralLock = new Object();
    private List<String> cachedTerminal = List.of();
    private byte[] cachedFramebuffer = new byte[0];
    private CPUStatus.CPUState cachedState = CPUStatus.CPUState.HALTED;
    private boolean peripheralsDirty = true;
    private volatile boolean cpuStateChanged = false;

    public record PeripheralSnapshot(List<String> terminal, CPUStatus.CPUState state) {}

    public SystemOnChip() {
        var memory = new MemoryRegion(0x80000000, 16 * 1024 * 1024, true, true);
        cpu.memory.add(memory);
    }

    public void markCpuStateChanged() {
        cpuStateChanged = true;
    }

    public boolean consumeCpuStateChanged() {
        if (cpuStateChanged) {
            cpuStateChanged = false;
            return true;
        }
        return false;
    }

    public void publishPeripherals(List<String> terminal, CPUStatus.CPUState state) {
        synchronized (peripheralLock) {
            cachedTerminal = terminal;
            cachedState = state;
            peripheralsDirty = true;
        }
    }

    public PeripheralSnapshot drainPeripherals() {
        synchronized (peripheralLock) {
            if (!peripheralsDirty) {
                return null;
            }
            peripheralsDirty = false;
            return new PeripheralSnapshot(cachedTerminal, cachedState);
        }
    }

    public void toggle(Path path) throws Exception {
        var programBinary = Files.readAllBytes(path);
        cpu.loadELF(programBinary);
        cpu.reset(cpu.getState() == CPUStatus.CPUState.RUNNING);
        markCpuStateChanged();
        resetRequested = true;
    }

    public void reset(boolean off) {
        if (cpu.getState() == CPUStatus.CPUState.RUNNING) {
            cpu.reset(off);
            markCpuStateChanged();
            resetRequested = true;
        }
    }

    public boolean consumeResetRequested() {
        if (resetRequested) {
            resetRequested = false;
            return true;
        }
        return false;
    }

    public boolean hasObservableChanges() {
        return cpuStateChanged || internalFramebuffer.isDirty();
    }

    public CompoundTag serializeUpdateTag(HolderLookup.Provider provider) {
        CompoundTag tag = new CompoundTag();
        var snapshot = cpu.takeSnapshot();
        tag.putByte("state", (byte) (snapshot.state != null ? snapshot.state.ordinal() : CPUStatus.CPUState.HALTED.ordinal()));
        return tag;
    }

    public void serializeNBTFile(Level level) {
        Path worldDir = level.getServer()
                .getWorldPath(LevelResource.ROOT)
                .resolve("rattlecomputing/state");

        Path file = worldDir
                .resolve(uuid + ".dat");

        try {
            Files.createDirectories(worldDir);
            var snapshot = cpu.takeSnapshot();
            if (snapshot.state == CPUStatus.CPUState.RUNNING) {
                CompoundTag tag = new CompoundTag();
                int idx = 0;
                for (MemoryRegion region : cpu.memory) {
                    if (!region.write) continue;
                    tag.putInt("mem_count" + idx, idx);
                    tag.putInt("mem_base" + idx, region.getBase());
                    tag.putInt("mem_size" + idx, region.getSize());
                    tag.putByteArray("mem_data" + idx, region.getData());
                    idx++;
                }
                tag.putInt("mem_region_count", idx);

                NbtIo.writeCompressed(tag, file);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void deserializeNBTFile(Level level) {
        Path worldDir = level.getServer()
                .getWorldPath(LevelResource.ROOT)
                .resolve("rattlecomputing/state");
        Path file = worldDir
                .resolve(uuid + ".dat");

        try {
            CompoundTag tag = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
            int regionCount = tag.getInt("mem_region_count");
            for (int i = 0; i < regionCount; i++) {
                int base = tag.getInt("mem_base" + i);
                byte[] data = tag.getByteArray("mem_data" + i);
                for (MemoryRegion region : cpu.memory) {
                    if (region.getBase() == base) {
                        region.loadData(data);
                        break;
                    }
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag cpuTag = new CompoundTag();
        CompoundTag csrTag = new CompoundTag();
        var snapshot = cpu.takeSnapshot();

        if (snapshot.state == null) {
            snapshot.state = CPUStatus.CPUState.HALTED;
        }

        var dump = snapshot.csrState;
        for (Integer addr : dump.keySet()) {
            csrTag.putInt(addr.toString(), dump.get(addr));
        }

        cpuTag.putByte("state", (byte) snapshot.state.ordinal());
        cpuTag.putByte("exception_cause", (byte) (snapshot.exceptionCause != null ? snapshot.exceptionCause.ordinal() : 0));
        cpuTag.putUUID("id", uuid);
        cpuTag.putInt("pc", snapshot.pc);
        cpuTag.putInt("entry", snapshot.entry);
        cpuTag.putInt("cycle", snapshot.cycle);
        cpuTag.putIntArray("registers", snapshot.registers);
        cpuTag.put("csr", csrTag);

        return cpuTag;
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag compoundTag) {
        var snapshot = new CPUSnapshot();
        snapshot.state = CPUStatus.CPUState.values()[compoundTag.getByte("state")];
        snapshot.exceptionCause = CPUStatus.ExceptionCause.values()[compoundTag.getByte("exception_cause")];
        snapshot.pc = compoundTag.getInt("pc");
        snapshot.entry = compoundTag.getInt("entry");
        snapshot.cycle = compoundTag.getInt("cycle");
        snapshot.registers = compoundTag.getIntArray("registers");
        snapshot.csrState = new LinkedHashMap<>();
        var csr = compoundTag.getCompound("csr");

        for (String key : csr.getAllKeys()) {
            int value = csr.getInt(key);
            snapshot.csrState.put(Integer.parseInt(key), value);
        }

        cpu.restoreFromSnapshot(snapshot);
        if (compoundTag.hasUUID("id")) {
            uuid = compoundTag.getUUID("id");
        }
    }
}

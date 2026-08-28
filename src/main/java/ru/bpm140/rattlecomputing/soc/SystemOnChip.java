package ru.bpm140.rattlecomputing.soc;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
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
import java.util.UUID;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

public class SystemOnChip implements INBTSerializable<CompoundTag> {
    public final CPU cpu = new CPU();
    public final Bus bus = new Bus();
    public final FramebufferDevice internalFramebuffer = new FramebufferDevice(40, 34);
    private boolean cpuStateChanged = false;
    private boolean resetRequested = false;
    private UUID uuid = UUID.randomUUID();

    public SystemOnChip() {
        var memory = new MemoryRegion(0x80000000, 16 * 1024 * 1024, true, true);
        cpu.memory.add(memory);
        cpu.bus.attach(internalFramebuffer);
    }

    public void tick(int steps) {
        var before = cpu.getState();
        if (before == CPUStatus.CPUState.RUNNING) {
            for (int i = 0; i < steps; i++) {
                cpu.step();
            }
        }
        if (cpu.getState() != before) {
            cpuStateChanged = true;
        }
    }

    public void toggle(Path path) throws Exception {
        var programBinary = Files.readAllBytes(path);
        cpu.loadELF(programBinary);
        cpu.reset(cpu.getState() == CPUStatus.CPUState.RUNNING);
        cpuStateChanged = true;
        resetRequested = true;
    }

    public void reset(boolean off) {
        if (cpu.getState() == CPUStatus.CPUState.RUNNING) {
            cpu.reset(off);
            cpuStateChanged = true;
            resetRequested = true;
        }
    }

    public boolean isCpuStateChanged() {
        if (cpuStateChanged) {
            cpuStateChanged = false;
            return true;
        }
        return false;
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
        CompoundTag tag = new CompoundTag();
        var snapshot = cpu.takeSnapshot();

        if (snapshot.state == null) {
            snapshot.state = CPUStatus.CPUState.HALTED;
        }
        tag.putByte("state", (byte) snapshot.state.ordinal());
        tag.putByte("exception_cause", (byte) (snapshot.exceptionCause != null ? snapshot.exceptionCause.ordinal() : 0));
        tag.putUUID("id", uuid);
        tag.putInt("pc", snapshot.pc);
        tag.putInt("entry", snapshot.entry);
        tag.putInt("cycle", snapshot.cycle);
        tag.putIntArray("registers", snapshot.registers);
        tag.putInt("mip", snapshot.mip);
        tag.putInt("mie", snapshot.mie);
        tag.putInt("mtvec", snapshot.mtvec);
        tag.putInt("mepc", snapshot.mepc);
        tag.putInt("mcause", snapshot.mcause);
        tag.putInt("mtval", snapshot.mtval);
        tag.putInt("mstatus", snapshot.mstatus);

        return tag;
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
        snapshot.mip = compoundTag.getInt("mip");
        snapshot.mie = compoundTag.getInt("mie");
        snapshot.mtvec = compoundTag.getInt("mtvec");
        snapshot.mepc = compoundTag.getInt("mepc");
        snapshot.mcause = compoundTag.getInt("mcause");
        snapshot.mtval = compoundTag.getInt("mtval");
        snapshot.mstatus = compoundTag.getInt("mstatus");
        cpu.restoreFromSnapshot(snapshot);
        if (compoundTag.hasUUID("id")) {
            uuid = compoundTag.getUUID("id");
        }
    }
}

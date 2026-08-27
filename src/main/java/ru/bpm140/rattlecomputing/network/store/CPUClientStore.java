package ru.bpm140.rattlecomputing.network.store;

import net.minecraft.core.BlockPos;
import ru.bpm140.rottenmangal.CPUStatus;

import java.util.*;

public class CPUClientStore {
    private static final int MAX_SIZE = 512;

    public record CpuSnapshot(CPUStatus.CPUState state, List<String> terminal, byte[] framebuffer) {
        public static final CpuSnapshot EMPTY = new CpuSnapshot(CPUStatus.CPUState.HALTED, List.of(), new byte[0]);
    }

    private static final Map<BlockPos, CpuSnapshot> SNAPSHOTS = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<BlockPos, CpuSnapshot> eldest) {
            return size() > MAX_SIZE;
        }
    };
    private static final List<CpuListener> LISTENERS = new ArrayList<>();

    public static void applyFull(BlockPos pos, CpuSnapshot snapshot) {
        SNAPSHOTS.put(pos, snapshot);

        for (var l : LISTENERS) {
            l.onCpuUpdate(pos, snapshot);
        }
    }

    public static void applyState(BlockPos pos, CPUStatus.CPUState state) {
        CpuSnapshot old = SNAPSHOTS.getOrDefault(pos, CpuSnapshot.EMPTY);
        applyFull(pos, new CpuSnapshot(state, old.terminal(), old.framebuffer()));
    }

    public static void applyTerminal(BlockPos pos, List<String> terminal) {
        CpuSnapshot old = SNAPSHOTS.getOrDefault(pos, CpuSnapshot.EMPTY);
        applyFull(pos, new CpuSnapshot(old.state(), terminal, old.framebuffer()));
    }

    public static CpuSnapshot get(BlockPos pos) {
        return SNAPSHOTS.getOrDefault(pos, CpuSnapshot.EMPTY);
    }

    public static void subscribe(CpuListener listener) {
        LISTENERS.add(listener);
    }

    public static void unsubscribe(CpuListener listener) {
        LISTENERS.remove(listener);
    }

    public interface CpuListener {
        void onCpuUpdate(BlockPos pos, CpuSnapshot snapshot);
    }
}

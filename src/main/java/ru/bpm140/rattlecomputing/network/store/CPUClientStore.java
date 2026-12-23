package ru.bpm140.rattlecomputing.network.store;

import net.minecraft.core.BlockPos;
import ru.bpm140.rottenmangal.CPUStatus;

import java.util.*;

public class CPUClientStore {
    private static final int MAX_SIZE = 512;

    public record CpuSnapshot(CPUStatus.CPUState state, List<String> terminal) {
        public static final CpuSnapshot EMPTY = new CpuSnapshot(CPUStatus.CPUState.HALTED, List.of());
    }

    private static final Map<BlockPos, CpuSnapshot> snapshots = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<BlockPos, CpuSnapshot> eldest) {
            return size() > MAX_SIZE;
        }
    };
    private static final List<CpuListener> listeners = new ArrayList<>();

    public static void applyFull(BlockPos pos, CpuSnapshot snapshot) {
        snapshots.put(pos, snapshot);

        for (var l : listeners) {
            l.onCpuUpdate(pos, snapshot);
        }
    }

    public static void applyState(BlockPos pos, CPUStatus.CPUState state) {
        CpuSnapshot old = snapshots.getOrDefault(pos, CpuSnapshot.EMPTY);
        applyFull(pos, new CpuSnapshot(state, old.terminal()));
    }

    public static void removeState(BlockPos pos) {
        snapshots.remove(pos);
    }

    public static void applyTerminal(BlockPos pos, List<String> terminal) {
        CpuSnapshot old = snapshots.getOrDefault(pos, CpuSnapshot.EMPTY);
        applyFull(pos, new CpuSnapshot(old.state(), terminal));
    }

    public static CpuSnapshot get(BlockPos pos) {
        return snapshots.getOrDefault(pos, CpuSnapshot.EMPTY);
    }

    public static void subscribe(CpuListener listener) {
        listeners.add(listener);
    }

    public static void unsubscribe(CpuListener listener) {
        listeners.remove(listener);
    }

    public interface CpuListener {
        void onCpuUpdate(BlockPos pos, CpuSnapshot snapshot);
    }
}

package ru.bpm140.rattlecomputing.soc;

import ru.bpm140.rattlecomputing.blockentities.MCURackBlockEntity;

import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class CpuScheduler implements AutoCloseable {
    public static final int POOL_SIZE = 4;
    public static final long SLICE_TICKRATE = 16_000_000L;
    public static final long TARGET_HZ = 1000000;
    public volatile boolean running = true;


    private static final AtomicInteger POOL_THREADS = new AtomicInteger(1);
    private static volatile CpuScheduler INSTANCE;

    public static CpuScheduler get() {
        CpuScheduler s = INSTANCE;
        if (s == null) {
            synchronized (CpuScheduler.class) {
                s = INSTANCE;
                if (s == null) {
                    s = INSTANCE = new CpuScheduler();
                }
            }
        }
        return s;
    }

    public static void shutdown() {
        synchronized (CpuScheduler.class) {
            CpuScheduler s = INSTANCE;
            if (s != null) {
                s.close();
                INSTANCE = null;
            }
        }
    }

    private final Set<MCURackBlockEntity> active = new CopyOnWriteArraySet<>();
    private final ThreadPoolExecutor pool;
    private final ScheduledExecutorService pump;

    public CpuScheduler() {
        ThreadFactory threadFactory = r -> {
            Thread t = new Thread(r, "MCU-CPU-" + POOL_THREADS.getAndIncrement());
            t.setDaemon(true);
            return t;
        };

        // кастрюли гремят
        this.pool = new ThreadPoolExecutor(
                POOL_SIZE, POOL_SIZE,
                0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(1024),
                threadFactory,
                new ThreadPoolExecutor.CallerRunsPolicy()
        );
        // запускай насос
        this.pump = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "MCU-SlicePump");
            t.setDaemon(true);
            return t;
        });

        this.pump.scheduleWithFixedDelay(this::pumpSlices, 0,
                SLICE_TICKRATE / 1_000_000L, TimeUnit.MILLISECONDS);
    }

    public void register(MCURackBlockEntity mcu) {
        active.add(mcu);
    }

    public void unregister(MCURackBlockEntity mcu) {
        active.remove(mcu);
    }

    private void pumpSlices() {
        if (!running) {
            return;
        }

        for (MCURackBlockEntity mcu : active) {
            if (!mcu.tryAcquireSliceWork()) {
                continue;
            }
            try {
                pool.execute(() -> {
                    try {
                        if (!active.contains(mcu)) {
                            return;
                        }
                        mcu.runSlice(SLICE_TICKRATE, TARGET_HZ);
                    } finally {
                        mcu.releaseSliceWork();
                    }
                });
            } catch (RejectedExecutionException e) {
                mcu.releaseSliceWork();
            }
        }
    }

    @Override
    public void close() {
        pump.shutdownNow();
        pool.shutdownNow();
    }
}

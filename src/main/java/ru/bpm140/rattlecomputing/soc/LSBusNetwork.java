package ru.bpm140.rattlecomputing.soc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import ru.bpm140.rattlecomputing.blockentities.LSBusBlockEntity;
import ru.bpm140.rattlecomputing.blockentities.RackBlockEntity;
import ru.bpm140.rattlecomputing.blocks.BusCableBlock;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

public final class LSBusNetwork {
    private static final int MAX_CABLE_BLOCKS = 4096;

    private LSBusNetwork() {
    }

    public static Map<BlockPos, LSBusBlockEntity> collectDevices(ServerLevel level, BlockPos controllerPos) {
        Map<BlockPos, LSBusBlockEntity> devices = new LinkedHashMap<>();
        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();

        for (Direction direction : Direction.values()) {
            BlockPos neighbor = controllerPos.relative(direction);

            if (!level.isLoaded(neighbor)) {
                continue;
            }

            if (level.getBlockState(neighbor).getBlock() instanceof BusCableBlock) {
                if (visited.add(neighbor)) {
                    queue.add(neighbor);
                }
            } else if (level.getBlockEntity(neighbor) instanceof LSBusBlockEntity module) {
                devices.putIfAbsent(neighbor, module);
            }
        }

        while (!queue.isEmpty() && visited.size() <= MAX_CABLE_BLOCKS) {
            BlockPos cablePos = queue.poll();

            for (Direction direction : Direction.values()) {
                BlockPos neighbor = cablePos.relative(direction);

                if (!level.isLoaded(neighbor)) {
                    continue;
                }

                BlockState state = level.getBlockState(neighbor);

                if (state.getBlock() instanceof BusCableBlock) {
                    if (visited.add(neighbor)) {
                        queue.add(neighbor);
                    }
                } else if (level.getBlockEntity(neighbor) instanceof LSBusBlockEntity module) {
                    devices.putIfAbsent(neighbor, module);
                }
            }
        }

        return devices;
    }

    public static void requestRescanFrom(ServerLevel level, BlockPos origin) {
        if (level.getBlockEntity(origin) instanceof RackBlockEntity controller
                && controller.hasMcuModule()) {
            controller.requestBusRescan();
        }

        for (Direction direction : Direction.values()) {
            BlockPos neighbor = origin.relative(direction);

            if (level.isLoaded(neighbor)
                    && level.getBlockEntity(neighbor) instanceof RackBlockEntity controller
                    && controller.hasMcuModule()) {
                controller.requestBusRescan();
            }
        }

        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> starts = new LinkedHashSet<>();

        if (level.getBlockState(origin).getBlock() instanceof BusCableBlock) {
            starts.add(origin);
        }

        for (Direction direction : Direction.values()) {
            BlockPos neighbor = origin.relative(direction);

            if (level.isLoaded(neighbor) && level.getBlockState(neighbor).getBlock() instanceof BusCableBlock) {
                starts.add(neighbor);
            }
        }

        for (BlockPos start : starts) {
            if (visited.add(start)) {
                queue.add(start);
            }
        }

        while (!queue.isEmpty() && visited.size() <= MAX_CABLE_BLOCKS) {
            BlockPos cablePos = queue.poll();

            for (Direction direction : Direction.values()) {
                BlockPos neighbor = cablePos.relative(direction);

                if (!level.isLoaded(neighbor)) {
                    continue;
                }

                if (level.getBlockEntity(neighbor) instanceof RackBlockEntity controller
                        && controller.hasMcuModule()) {
                    controller.requestBusRescan();
                }

                if (level.getBlockState(neighbor).getBlock() instanceof BusCableBlock && visited.add(neighbor)) {
                    queue.add(neighbor);
                }
            }
        }
    }
}

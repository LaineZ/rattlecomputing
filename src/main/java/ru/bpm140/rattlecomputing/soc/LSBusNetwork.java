package ru.bpm140.rattlecomputing.soc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import ru.bpm140.rattlecomputing.blockentities.LSBusBlockEntity;
import ru.bpm140.rattlecomputing.blockentities.RackBlockEntity;
import ru.bpm140.rattlecomputing.blocks.BusCableBlock;
import ru.bpm140.rattlecomputing.blocks.RackBlock;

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
        BlockState controllerState = level.getBlockState(controllerPos);

        for (Direction direction : Direction.values()) {
            BlockPos neighbor = controllerPos.relative(direction);

            if (!level.isLoaded(neighbor)) {
                continue;
            }

            if (level.getBlockState(neighbor).getBlock() instanceof BusCableBlock) {
                if (controllerState.getBlock() instanceof RackBlock
                        && !RackBlock.canConnectCableOnSide(controllerState, direction)) {
                    continue;
                }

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
        BlockState originState = level.getBlockState(origin);
        boolean originIsCable = originState.getBlock() instanceof BusCableBlock;

        if (level.getBlockEntity(origin) instanceof RackBlockEntity controller
                && controller.hasMcuModule()) {
            controller.requestBusRescan();
        }

        for (Direction direction : Direction.values()) {
            BlockPos neighbor = origin.relative(direction);

            if (!level.isLoaded(neighbor)
                    || !(level.getBlockEntity(neighbor) instanceof RackBlockEntity controller)
                    || !controller.hasMcuModule()) {
                continue;
            }

            if (originIsCable) {
                BlockState rackState = level.getBlockState(neighbor);

                if (rackState.getBlock() instanceof RackBlock
                        && !RackBlock.canConnectCableOnSide(rackState, direction.getOpposite())) {
                    continue;
                }
            }

            controller.requestBusRescan();
        }

        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> starts = new LinkedHashSet<>();

        if (originIsCable) {
            starts.add(origin);
        }

        for (Direction direction : Direction.values()) {
            BlockPos neighbor = origin.relative(direction);

            if (!level.isLoaded(neighbor) || !(level.getBlockState(neighbor).getBlock() instanceof BusCableBlock)) {
                continue;
            }

            if (originState.getBlock() instanceof RackBlock
                    && !RackBlock.canConnectCableOnSide(originState, direction)) {
                continue;
            }

            starts.add(neighbor);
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
                    BlockState rackState = level.getBlockState(neighbor);

                    if (rackState.getBlock() instanceof RackBlock
                            && !RackBlock.canConnectCableOnSide(rackState, direction.getOpposite())) {
                        continue;
                    }

                    controller.requestBusRescan();
                }

                if (level.getBlockState(neighbor).getBlock() instanceof BusCableBlock && visited.add(neighbor)) {
                    queue.add(neighbor);
                }
            }
        }
    }
}

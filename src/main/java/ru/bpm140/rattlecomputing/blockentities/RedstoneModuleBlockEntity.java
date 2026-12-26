
package ru.bpm140.rattlecomputing.blockentities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import ru.bpm140.rattlecomputing.Rattlecomputing;
import ru.bpm140.rottenmangal.lsbus.LSDevice;
import ru.bpm140.rottenmangal.utils.ByteOYobstvo;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicIntegerArray;

public class RedstoneModuleBlockEntity extends LSBusBlockEntity {

    public static final int BUS_TYPE = 1;

    private final BusDevice device = new BusDevice();

    public RedstoneModuleBlockEntity(
            BlockPos pos,
            BlockState blockState
    ) {
        super(
                Rattlecomputing.REDSTONE_MODULE_BLOCK_ENTITY.get(),
                pos,
                blockState
        );
    }

    @Override
    public int getBusType() {
        return BUS_TYPE;
    }

    @Override
    public LSDevice getDevice() {
        return device;
    }

    public void tick() {
        if (level == null || level.isClientSide) {
            return;
        }

        // input reading
        for (Direction direction : Direction.values()) {
            int side = direction.ordinal();

            device.input.set(
                    side,
                    level.getSignal(
                            worldPosition.relative(direction),
                            direction.getOpposite()
                    ) & 0xF
            );
        }

        // output setting
        if (device.outputDirty.getAndSet(false)) {
            level.updateNeighborsAt(
                    worldPosition,
                    getBlockState().getBlock()
            );
        }
    }

    public int getOutputSignal(Direction side) {
        return device.output.get(side.ordinal()) & 0xF;
    }


    private final class BusDevice implements LSDevice {

        private final AtomicIntegerArray input =
                new AtomicIntegerArray(6);

        private final AtomicIntegerArray output =
                new AtomicIntegerArray(6);

        private final AtomicBoolean outputDirty =
                new AtomicBoolean(false);

        @Override
        public int typeId() {
            return getBusType();
        }

        @Override
        public byte[] handle(byte[] value, boolean read) {
            if (read) {
                int result = 0;

                for (int side = 0; side < 6; side++) {
                    result |= (input.get(side) & 0xF) << (side * 4);
                }

                return ByteOYobstvo.toLeBytes(result);
            }

            int data = ByteOYobstvo.fromBeBytes(value);

            for (int side = 0; side < 6; side++) {
                int newOutput = (data >>> (side * 4)) & 0xF;

                if (output.getAndSet(side, newOutput) != newOutput) {
                    outputDirty.set(true);
                }
            }

            return ByteOYobstvo.toLeBytes(data & 0x00FF_FFFF);
        }
    }
}

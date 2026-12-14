package ru.bpm140.rattlecomputing.blockentities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import org.jetbrains.annotations.Nullable;
import ru.bpm140.rattlecomputing.Rattlecomputing;
import ru.bpm140.rattlecomputing.blocks.RedstoneModuleBlock;
import ru.bpm140.rattlecomputing.soc.BusNetwork;
import ru.bpm140.rottenmangal.interfaces.Device;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicIntegerArray;

public class RedstoneModuleBlockEntity extends BlockEntity {
    public static final int MIN_ADDRESS = 0;
    public static final int MAX_ADDRESS = 255;
    public static final int BUS_TYPE = 1;

    private int busAddress = MIN_ADDRESS;
    private final BusDevice device = new BusDevice();

    @Nullable
    private McuBlockEntity controller;

    public RedstoneModuleBlockEntity(BlockPos pos, BlockState blockState) {
        super(Rattlecomputing.REDSTONE_MODULE_BLOCK_ENTITY.get(), pos, blockState);
    }

    public void tick() {
        if (level == null || level.isClientSide) {
            return;
        }

        // input reading
        for (Direction direction : Direction.values()) {
            int side = direction.get3DDataValue();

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

    public Device getDevice() {
        return device;
    }

    public int getBusAddress() {
        return busAddress;
    }

    public void setBusAddress(int address) {
        int clamped = Math.max(MIN_ADDRESS, Math.min(MAX_ADDRESS, address));

        if (clamped == busAddress) {
            return;
        }

        busAddress = clamped;
        setChanged();
        requestBusRescan();
    }

    public void setController(McuBlockEntity controller) {
        this.controller = controller;
    }

    public void clearController(McuBlockEntity controller) {
        if (this.controller == controller) {
            this.controller = null;
        }
    }

    private void requestBusRescan() {
        if (level == null || level.isClientSide) {
            return;
        }

        if (controller != null && !controller.isRemoved()) {
            controller.requestBusRescan();
            return;
        }

        if (level instanceof ServerLevel serverLevel) {
            BusNetwork.requestRescanFrom(serverLevel, worldPosition);
        }
    }

    public int getOutputSignal(Direction side) {
        return device.output.get(side.ordinal()) & 0xF;
    }

    @Override
    public void onLoad() {
        super.onLoad();

        if (level instanceof ServerLevel serverLevel) {
            BusNetwork.requestRescanFrom(serverLevel, worldPosition);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);

        if (tag.contains("bus_address")) {
            busAddress = Math.max(MIN_ADDRESS, Math.min(MAX_ADDRESS, tag.getInt("bus_address")));
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        tag.putInt("bus_address", busAddress);
    }

    private final class BusDevice implements Device {
        private final AtomicIntegerArray input = new AtomicIntegerArray(6);
        private final AtomicIntegerArray output = new AtomicIntegerArray(6);
        private final AtomicBoolean outputDirty = new AtomicBoolean(false);

        @Override
        public int typeId() {
            return BUS_TYPE;
        }

        @Override
        public int handle(int value, boolean read) {
            if (read) {
                int result = 0;

                for (int side = 0; side < 6; side++) {
                    result |= (input.get(side) & 0xF) << (side * 4);
                }

                return result;
            }

            for (int side = 0; side < 6; side++) {
                int newOutput = (value >>> (side * 4)) & 0xF;

                if (output.getAndSet(side, newOutput) != newOutput) {
                    outputDirty.set(true);
                }
            }

            return value & 0x00FF_FFFF;
        }
    }
}

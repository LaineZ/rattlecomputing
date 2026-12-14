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
import org.jetbrains.annotations.Nullable;
import ru.bpm140.rattlecomputing.Rattlecomputing;
import ru.bpm140.rattlecomputing.blocks.RedstoneModuleBlock;
import ru.bpm140.rattlecomputing.soc.BusNetwork;
import ru.bpm140.rottenmangal.interfaces.Device;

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
        device.output = blockState.getValue(RedstoneModuleBlock.POWER) & 0xF;
    }

    public void tick() {
        if (level == null || level.isClientSide) {
            return;
        }

        Direction inputSide = getBlockState().getValue(RedstoneModuleBlock.FACING);
        device.input = level.getSignal(worldPosition.relative(inputSide), inputSide.getOpposite()) & 0xF;

        int output = device.output & 0xF;
        BlockState state = getBlockState();

        if (state.getValue(RedstoneModuleBlock.POWER) != output) {
            level.setBlock(worldPosition, state.setValue(RedstoneModuleBlock.POWER, output), Block.UPDATE_ALL);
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
        private volatile int output;
        private volatile int input;

        @Override
        public int typeId() {
            return BUS_TYPE;
        }

        @Override
        public int handle(int value, boolean read) {
            if (read) {
                return input & 0xF;
            }

            output = value & 0xF;
            return output;
        }
    }
}

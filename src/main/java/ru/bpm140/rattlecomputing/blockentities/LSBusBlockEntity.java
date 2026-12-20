
package ru.bpm140.rattlecomputing.blockentities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import ru.bpm140.rattlecomputing.soc.LSBusNetwork;
import ru.bpm140.rottenmangal.lsbus.LSDevice;

public abstract class LSBusBlockEntity extends BlockEntity {

    public static final int MIN_ADDRESS = 1;
    public static final int MAX_ADDRESS = 255;

    private int busAddress = MIN_ADDRESS;

    @Nullable
    private RackBlockEntity controller;

    protected LSBusBlockEntity(
            BlockEntityType<?> type,
            BlockPos pos,
            BlockState state
    ) {
        super(type, pos, state);
    }

    public abstract LSDevice getDevice();
    public abstract int getBusType();

    public final int getBusAddress() {
        return busAddress;
    }

    public final void setBusAddress(int address) {
        int clamped = Math.clamp(address,
                MIN_ADDRESS, MAX_ADDRESS);

        if (clamped == busAddress) {
            return;
        }

        busAddress = clamped;
        setChanged();

        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(
                    worldPosition,
                    getBlockState(),
                    getBlockState(),
                    Block.UPDATE_ALL
            );
        }

        requestBusRescan();
    }

    public final void setController(RackBlockEntity controller) {
        this.controller = controller;
    }

    public final void clearController(RackBlockEntity controller) {
        if (this.controller == controller) {
            this.controller = null;
        }
    }

    protected final void requestBusRescan() {
        if (level == null || level.isClientSide) {
            return;
        }

        if (controller != null && !controller.isRemoved()) {
            controller.requestBusRescan();
            return;
        }

        if (level instanceof ServerLevel serverLevel) {
            LSBusNetwork.requestRescanFrom(
                    serverLevel,
                    worldPosition
            );
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();

        if (level instanceof ServerLevel serverLevel) {
            LSBusNetwork.requestRescanFrom(
                    serverLevel,
                    worldPosition
            );
        }
    }

    @Override
    protected void loadAdditional(
            CompoundTag tag,
            HolderLookup.Provider provider
    ) {
        super.loadAdditional(tag, provider);

        if (tag.contains("bus_address")) {
            busAddress = Math.clamp(tag.getInt("bus_address"),
                    MIN_ADDRESS, MAX_ADDRESS);
        }
    }

    @Override
    protected void saveAdditional(
            CompoundTag tag,
            HolderLookup.Provider provider
    ) {
        super.saveAdditional(tag, provider);
        tag.putInt("bus_address", busAddress);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider provider) {
        CompoundTag tag = super.getUpdateTag(provider);
        tag.putInt("bus_address", busAddress);
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}

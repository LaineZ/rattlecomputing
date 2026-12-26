package ru.bpm140.rattlecomputing.blockentities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import ru.bpm140.rattlecomputing.Rattlecomputing;
import ru.bpm140.rattlecomputing.blocks.ColorLampBlock;
import ru.bpm140.rattlecomputing.client.ClientPacketHandler;
import ru.bpm140.rottenmangal.lsbus.LSDevice;
import ru.bpm140.rottenmangal.utils.ByteOYobstvo;

import java.util.concurrent.atomic.AtomicInteger;

public class ColorLampBlockEntity extends LSBusBlockEntity {
    private int color = 0x000000;
    private final BusDevice device = new BusDevice();

    public ColorLampBlockEntity(BlockPos pos, BlockState blockState) {
        super(Rattlecomputing.COLOR_LAMP_BLOCK_ENTITY.get(), pos, blockState);
    }

    public int getColor() {
        return color;
    }

    public int getLightLevel() {
        int rgb = color & 0xFFFFFF;
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        int max = Math.max(r, Math.max(g, b));

        if (max == 0) {
            return 0;
        }

        return Math.max(1, max * 15 / 255);
    }

    public void tick() {
        if (level == null || level.isClientSide) {
            return;
        }

        if (device.color.get() != color) {
            color = device.color.get();
            setChanged();

            int light = getLightLevel();

            BlockState state = level.getBlockState(worldPosition);

            if (state.getValue(ColorLampBlock.LIGHT_LEVEL) != light) {
                level.setBlock(
                        worldPosition,
                        state.setValue(ColorLampBlock.LIGHT_LEVEL, light),
                        Block.UPDATE_ALL
                );
            }

            level.sendBlockUpdated(
                    worldPosition,
                    getBlockState(),
                    getBlockState(),
                    Block.UPDATE_ALL
            );
        }
    }

    @Override
    public int getBusType() {
        return 3;
    }

    @Override
    public LSDevice getDevice() {
        return device;
    }

    @Override
    public void onLoad() {
        super.onLoad();
    }

    @Override
    public void setRemoved() {
        super.setRemoved();

        if (level != null && !level.isClientSide) {
            var lightManager = level.getAuxLightManager(worldPosition);

            if (lightManager != null) {
                lightManager.removeLightAt(worldPosition);
            }
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);

        if (tag.contains("color")) {
            color = tag.getInt("color") & 0xFFFFFF;
        }

        if (level != null && level.isClientSide) {
            ClientPacketHandler.refreshBlockRender(worldPosition);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        tag.putInt("color", color);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider provider) {
        CompoundTag tag = super.getUpdateTag(provider);
        tag.putInt("color", color);
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    private final class BusDevice implements LSDevice {
        private final AtomicInteger color =
                new AtomicInteger(0x000000);

        @Override
        public int typeId() {
            return getBusType();
        }

        @Override
        public byte[] handle(byte[] value, boolean read) {

            if (!read) {
                color.set(ByteOYobstvo.fromBeBytes(value) & 0xFFFFFF);
            }

            return ByteOYobstvo.toBeBytes(color.get());
        }
    }
}

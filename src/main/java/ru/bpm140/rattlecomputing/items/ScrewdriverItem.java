package ru.bpm140.rattlecomputing.items;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.neoforged.neoforge.network.PacketDistributor;
import ru.bpm140.rattlecomputing.blockentities.LSBusBlockEntity;
import ru.bpm140.rattlecomputing.blocks.ILSBusBlock;
import ru.bpm140.rattlecomputing.network.packets.OpenModuleScreenPacket;

public class ScrewdriverItem extends Item {
    public ScrewdriverItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!(context.getLevel().getBlockState(context.getClickedPos()).getBlock() instanceof ILSBusBlock)) {
            return InteractionResult.PASS;
        }

        if (context.getLevel().isClientSide) {
            return InteractionResult.SUCCESS;
        }

        if (context.getPlayer() instanceof ServerPlayer player
                && context.getLevel().getBlockEntity(context.getClickedPos()) instanceof LSBusBlockEntity module) {
            PacketDistributor.sendToPlayer(player, new OpenModuleScreenPacket(module.getBlockPos(), module.getBusAddress()));
        }

        return InteractionResult.CONSUME;
    }
}

package ru.bpm140.rattlecomputing.network.server;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import ru.bpm140.rattlecomputing.blockentities.LSBusBlockEntity;
import ru.bpm140.rattlecomputing.items.ScrewdriverItem;
import ru.bpm140.rattlecomputing.network.packets.SetAddressPacket;

public class SetAddressHandler {
    public static void register(PayloadRegistrar registrar) {
        registrar.playToServer(
                SetAddressPacket.TYPE,
                SetAddressPacket.CODEC,
                SetAddressHandler::handle
        );
    }

    private static void handle(SetAddressPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) {
                return;
            }

            if (!(player.getMainHandItem().getItem() instanceof ScrewdriverItem)
                    && !(player.getOffhandItem().getItem() instanceof ScrewdriverItem)) {
                return;
            }

            ServerLevel level = player.serverLevel();
            if (!level.isLoaded(msg.pos())) {
                return;
            }

            if (player.blockPosition().distSqr(msg.pos()) > 64.0) {
                return;
            }

            if (level.getBlockEntity(msg.pos()) instanceof LSBusBlockEntity module) {
                module.setBusAddress(msg.address());
            }
        });
    }
}

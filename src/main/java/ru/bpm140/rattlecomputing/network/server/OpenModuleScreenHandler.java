package ru.bpm140.rattlecomputing.network.server;

import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import ru.bpm140.rattlecomputing.client.ClientPacketHandler;
import ru.bpm140.rattlecomputing.network.packets.OpenModuleScreenPacket;

public class OpenModuleScreenHandler {
    public static void register(PayloadRegistrar registrar) {
        registrar.playToClient(
                OpenModuleScreenPacket.TYPE,
                OpenModuleScreenPacket.CODEC,
                OpenModuleScreenHandler::handle
        );
    }

    private static void handle(OpenModuleScreenPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> ClientPacketHandler.openModuleScreen(msg.pos(), msg.address()));
    }
}

package ru.bpm140.rattlecomputing.network.server;

import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import ru.bpm140.rattlecomputing.network.packets.TextScreenPacket;
import ru.bpm140.rattlecomputing.network.store.CPUClientStore;

public class TextScreenPacketHandler {
    public static void register(PayloadRegistrar registrar) {
        registrar.playToClient(
                TextScreenPacket.TYPE,
                TextScreenPacket.CODEC,
                TextScreenPacketHandler::handle
        );
    }

    private static void handle(TextScreenPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            CPUClientStore.applyTerminal(msg.pos(), msg.items());
        });
    }
}

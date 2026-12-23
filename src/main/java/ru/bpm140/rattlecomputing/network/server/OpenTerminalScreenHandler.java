package ru.bpm140.rattlecomputing.network.server;

import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import ru.bpm140.rattlecomputing.client.ClientPacketHandler;
import ru.bpm140.rattlecomputing.network.packets.OpenTerminalScreenPacket;
import ru.bpm140.rattlecomputing.network.store.CPUClientStore;

public class OpenTerminalScreenHandler {
    public static void register(PayloadRegistrar registrar) {
        registrar.playToClient(
                OpenTerminalScreenPacket.TYPE,
                OpenTerminalScreenPacket.CODEC,
                OpenTerminalScreenHandler::handle
        );
    }

    private static void handle(OpenTerminalScreenPacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            CPUClientStore.applyTerminal(msg.pos(), msg.items());
            ClientPacketHandler.openTerminalScreen(msg.pos(), msg.items());
        });
    }
}

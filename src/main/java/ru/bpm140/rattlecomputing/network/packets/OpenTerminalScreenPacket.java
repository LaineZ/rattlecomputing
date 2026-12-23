package ru.bpm140.rattlecomputing.network.packets;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

public record OpenTerminalScreenPacket(BlockPos pos, List<String> items) implements CustomPacketPayload {

    public static final Type<OpenTerminalScreenPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("rattlecomputing", "open_terminal_screen"));

    public static final StreamCodec<FriendlyByteBuf, OpenTerminalScreenPacket> CODEC =
            StreamCodec.of(
                    (buf, msg) -> {
                        buf.writeBlockPos(msg.pos());
                        buf.writeCollection(msg.items(), FriendlyByteBuf::writeUtf);
                    },
                    buf -> new OpenTerminalScreenPacket(
                            buf.readBlockPos(),
                            buf.readCollection(ArrayList::new, FriendlyByteBuf::readUtf)
                    )
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}

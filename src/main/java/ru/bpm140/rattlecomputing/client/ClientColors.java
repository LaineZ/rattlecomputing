package ru.bpm140.rattlecomputing.client;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import ru.bpm140.rattlecomputing.Rattlecomputing;
import ru.bpm140.rattlecomputing.blockentities.ColorLampBlockEntity;

@EventBusSubscriber(modid = Rattlecomputing.MODID, value = Dist.CLIENT)
public class ClientColors {
    @SubscribeEvent
    public static void registerBlockColors(RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tintIndex) -> getLampColor(level, pos), Rattlecomputing.COLOR_LAMP.get());
    }

    private static int getLampColor(BlockAndTintGetter level, BlockPos pos) {
        if (level != null && pos != null && level.getBlockEntity(pos) instanceof ColorLampBlockEntity lamp) {
            return lamp.getColor();
        }

        return 0xFFFFFF;
    }
}

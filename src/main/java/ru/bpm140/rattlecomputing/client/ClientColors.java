package ru.bpm140.rattlecomputing.client;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import ru.bpm140.rattlecomputing.Rattlecomputing;
import ru.bpm140.rattlecomputing.blockentities.ColorLampBlockEntity;
import ru.bpm140.rattlecomputing.network.store.CPUClientStore;
import ru.bpm140.rottenmangal.CPUStatus;

@EventBusSubscriber(modid = Rattlecomputing.MODID, value = Dist.CLIENT)
public class ClientColors {
    private static final int LED_OFF = 0x1E1E1E;
    private static final int POWER_LED_ON = 0x20FF20;
    private static final int FAULT_LED_ON = 0xFF2020;

    @SubscribeEvent
    public static void registerBlockColors(RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tintIndex) -> getLampColor(level, pos), Rattlecomputing.COLOR_LAMP.get());
        event.register(ClientColors::getMcuRacLEDkColor, Rattlecomputing.MCU_RACK.get());
    }

    private static int getLampColor(BlockAndTintGetter level, BlockPos pos) {
        if (level != null && pos != null && level.getBlockEntity(pos) instanceof ColorLampBlockEntity lamp) {
            return lamp.getColor();
        }

        return 0xFFFFFF;
    }

    private static int getMcuRacLEDkColor(BlockState state, BlockAndTintGetter level, BlockPos pos, int tintIndex) {
        CPUStatus.CPUState cpuState = CPUStatus.CPUState.HALTED;

        if (state != null && pos != null) {
            cpuState = CPUClientStore.get(pos).state();
        }

        return switch (tintIndex) {
            case 2 -> cpuState == CPUStatus.CPUState.HALTED ? LED_OFF : POWER_LED_ON;
            case 0 -> cpuState == CPUStatus.CPUState.FAULT ? FAULT_LED_ON : LED_OFF;
            default -> LED_OFF;
        };
    }
}

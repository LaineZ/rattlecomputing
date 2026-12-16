package ru.bpm140.rattlecomputing;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import ru.bpm140.rattlecomputing.blockentities.LSBusBlockEntity;
import ru.bpm140.rattlecomputing.blockentities.RedstoneModuleBlockEntity;
import ru.bpm140.rattlecomputing.blocks.ILSBusBlock;
import ru.bpm140.rattlecomputing.blocks.RedstoneModuleBlock;
import ru.bpm140.rattlecomputing.items.ScrewdriverItem;
import ru.bpm140.rattlecomputing.screens.McuBlockScreen;

@EventBusSubscriber(modid = Rattlecomputing.MODID, value = Dist.CLIENT)
public class ClientScreens {
    private static final ResourceLocation MODULE_HUD_LAYER =
            ResourceLocation.fromNamespaceAndPath(Rattlecomputing.MODID, "module_address_hud");

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(
                Rattlecomputing.MCU_BLOCK_MENU.get(),
                McuBlockScreen::new
        );
    }

    @SubscribeEvent
    public static void registerGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, MODULE_HUD_LAYER, ClientScreens::renderModuleHud);
    }

    private static void renderModuleHud(GuiGraphics guiGraphics, DeltaTracker deltaTracker) {
        final int BOX_WIDTH = 256;
        final int BOX_HEIGHT = 20;

        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.player == null || minecraft.level == null || minecraft.screen != null
                || minecraft.options.hideGui) {
            return;
        }

        boolean holdingScrewdriver = minecraft.player.getMainHandItem().getItem() instanceof ScrewdriverItem
                || minecraft.player.getOffhandItem().getItem() instanceof ScrewdriverItem;

        if (!holdingScrewdriver || !(minecraft.hitResult instanceof BlockHitResult hit)) {
            return;
        }

        if (!(minecraft.level.getBlockState(hit.getBlockPos()).getBlock() instanceof ILSBusBlock)
                || !(minecraft.level.getBlockEntity(hit.getBlockPos()) instanceof LSBusBlockEntity module)) {
            return;
        }

        Component text = Component.translatable("gui.rattlecomputing.bus_address", module.getBusAddress());

        Component hintText = Component.translatable(
                "gui.rattlecomputing.configure_address",
                minecraft.options.keyUse.getTranslatedKeyMessage()
        );

        int x = (guiGraphics.guiWidth() - BOX_WIDTH) / 2;
        int y = guiGraphics.guiHeight() / 2 + 20;

        guiGraphics.fill(x - 4, y - 3, x + BOX_WIDTH + 4, y + BOX_HEIGHT + 10, 0x90000000);
        guiGraphics.drawString(minecraft.font, text, x, y, 0xFFFFFF, true);
        guiGraphics.drawString(minecraft.font, hintText, x, y + 10, 0xFFFFFF, true);

    }
}

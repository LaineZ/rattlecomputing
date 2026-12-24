package ru.bpm140.rattlecomputing.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import ru.bpm140.rattlecomputing.screens.AddressSetupScreen;
import ru.bpm140.rattlecomputing.screens.TerminalBlockScreen;

import java.util.List;

@OnlyIn(Dist.CLIENT)
public final class ClientPacketHandler {
    private ClientPacketHandler() {
    }

    public static void openModuleScreen(BlockPos pos, int address) {
        Minecraft.getInstance().setScreen(new AddressSetupScreen(pos, address));
    }

    public static void openTerminalScreen(BlockPos pos, List<String> lines) {
        Minecraft.getInstance().setScreen(new TerminalBlockScreen(pos, lines));
    }

    public static void refreshBlockRender(BlockPos pos) {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft.levelRenderer != null) {
            minecraft.levelRenderer.setBlocksDirty(
                    pos.getX(), pos.getY(), pos.getZ(),
                    pos.getX(), pos.getY(), pos.getZ()
            );
        }
    }
}

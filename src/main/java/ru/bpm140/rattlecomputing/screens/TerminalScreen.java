package ru.bpm140.rattlecomputing.screens;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import ru.bpm140.rattlecomputing.gui.components.TextScreen;
import ru.bpm140.rattlecomputing.network.store.CPUClientStore;
import ru.bpm140.rattlecomputing.soc.TerminalEmulator;

import java.util.List;

@OnlyIn(Dist.CLIENT)
public class TerminalScreen extends Screen implements CPUClientStore.CpuListener {
    private static final int FONT_WIDTH = 8;
    private static final int FONT_HEIGHT = 16;

    private final BlockPos pos;
    private final List<String> initialLines;
    private TextScreen terminal;
    private int terminalY;
    private boolean subscribed;

    public TerminalScreen(BlockPos pos, List<String> lines) {
        super(Component.translatable("block.rattlecomputing.terminal"));
        this.pos = pos;
        this.initialLines = List.copyOf(lines);
    }

    @Override
    protected void init() {
        super.init();

        int screenWidth = TerminalEmulator.COLS * FONT_WIDTH + 2;
        int screenHeight = TerminalEmulator.ROWS * FONT_HEIGHT + 2;
        int x = (width - screenWidth) / 2;
        terminalY = (height - screenHeight) / 2;
        terminal = new TextScreen(x, terminalY, TerminalEmulator.COLS, TerminalEmulator.ROWS);
        addRenderableOnly(terminal);
        applyTerminal(initialLines);

        if (!subscribed) {
            CPUClientStore.subscribe(this);
            subscribed = true;
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(guiGraphics, mouseX, mouseY, partialTick);
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        guiGraphics.drawCenteredString(
                this.font,
                this.title,
                this.width / 2,
                Math.max(8, terminalY - 14),
                0xFFFFFF
        );
    }

    @Override
    public void removed() {
        if (subscribed) {
            CPUClientStore.unsubscribe(this);
            subscribed = false;
        }

        super.removed();
    }

    @Override
    public void onCpuUpdate(BlockPos updatedPos, CPUClientStore.CpuSnapshot update) {
        if (pos.equals(updatedPos)) {
            applyTerminal(update.terminal());
        }
    }

    private void applyTerminal(List<String> lines) {
        if (terminal == null) {
            return;
        }

        for (int i = 0; i < TerminalEmulator.ROWS; i++) {
            terminal.setLine(i, i < lines.size() ? lines.get(i) : "");
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}

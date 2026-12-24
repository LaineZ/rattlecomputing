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
public class TerminalBlockScreen extends Screen implements CPUClientStore.CpuListener {
    private final BlockPos pos;
    private final List<String> initialLines;
    private TextScreen terminal;
    private boolean subscribed;

    public TerminalBlockScreen(BlockPos pos, List<String> lines) {
        super(Component.translatable("block.rattlecomputing.terminal"));
        this.pos = pos;
        this.initialLines = List.copyOf(lines);
    }

    @Override
    protected void init() {
        super.init();

        terminal = new TextScreen(0, 0, TerminalEmulator.COLS, TerminalEmulator.ROWS);

        int terminalY = (height - terminal.height) / 2;
        int terminalX = (width - terminal.width) / 2;

        terminal.setPosition(terminalX, terminalY);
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

package ru.bpm140.rattlecomputing.gui.components;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import ru.bpm140.rattlecomputing.Rattlecomputing;

import java.util.Arrays;

public class TextScreen implements Renderable {
    private final int x;
    private final int y;
    private final int charWidth;
    private final int charHeight;

    private final int width;
    private final int height;
    private char[][] screen;

    private static final int LEFT_BORDER_COLOR = 0xFF373737;
    private static final int RIGHT_BORDER_COLOR = 0xFF555555;
    private static final int FONT_WIDTH = 4;
    private static final int FONT_HEIHGT = 6;
    private static final int BACKGROUND_COLOR = 0xFF000000;

    private static final ResourceLocation SMALL_FONT = ResourceLocation.fromNamespaceAndPath(Rattlecomputing.MODID,
            "4x6");
    private static final Style STYLE = Style.EMPTY.withFont(SMALL_FONT);

    public TextScreen(int x, int y, int charWidth, int charHeight) {
        this.x = x;
        this.y = y;
        this.charHeight = charHeight;
        this.charWidth = charWidth;

        this.width = (charWidth * FONT_WIDTH + 2);
        this.height = (charHeight * FONT_HEIHGT + 2);
        this.screen = new char[charHeight][charWidth];
        clear();
    }

    public void clear() {
        for (int row = 0; row < charHeight; row++) {
            Arrays.fill(screen[row], ' ');
        }
    }

    public void setLine(int row, String text) {
        if (row < 0 || row >= charHeight) return;
        char[] chars = text.toCharArray();
        int len = Math.min(chars.length, charWidth);
        System.arraycopy(chars, 0, screen[row], 0, len);
        for (int i = len; i < charWidth; i++) {
            screen[row][i] = ' ';
        }
    }

    public void setChar(int row, int col, char ch) {
        if (row >= 0 && row < charHeight && col >= 0 && col < charWidth) {
            screen[row][col] = ch;
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        // top horizontal
        guiGraphics.hLine(x, x + width - 1, y, LEFT_BORDER_COLOR);
        // bottom horizontal
        guiGraphics.hLine(x, x + width - 2, y + height - 1, RIGHT_BORDER_COLOR);
        // left vertical
        int halfHeight = height / 2;
        int top = y + (height - halfHeight) / 2;
        int bottom = top + halfHeight - 1;
        guiGraphics.vLine(x - 1, top, bottom, LEFT_BORDER_COLOR);
        guiGraphics.vLine(x, y, y + height - 1, LEFT_BORDER_COLOR);
        // right vertical
        top = y + (height - halfHeight) / 2;
        bottom = top + halfHeight - 1;
        guiGraphics.vLine(x + width, top, bottom, LEFT_BORDER_COLOR);
        guiGraphics.vLine(x + width - 1, y, y + height, LEFT_BORDER_COLOR);
        // background!
        guiGraphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, BACKGROUND_COLOR);
        // font render, forget me for this shit
        for (int row = 0; row < charHeight; row++) {
            for (int col = 0; col < charWidth; col++) {
                char ch = screen[row][col];
                if (ch == ' ') continue;

                int charX = x + 2 + col * FONT_WIDTH;
                int charY = y - 1 + row * FONT_HEIHGT;

                Component charComponent = Component.literal(String.valueOf(ch))
                        .withStyle(STYLE);

                Font font = Minecraft.getInstance().font;

                font.drawInBatch(
                        charComponent,
                        charX, charY,
                        0x00FF00,
                        false,
                        guiGraphics.pose().last().pose(),
                        guiGraphics.bufferSource(),
                        Font.DisplayMode.NORMAL,
                        0,
                        15728880
                );
            }
        }

    }
}

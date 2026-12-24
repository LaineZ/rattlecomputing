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
    // use int for proper utf-8 handling 1 element - one code point
    private int[][] screen;

    private static final int LEFT_BORDER_COLOR = 0xFF373737;
    private static final int RIGHT_BORDER_COLOR = 0xFF555555;
    private static final int FONT_WIDTH = 4;
    private static final int FONT_HEIHGT = 8;
    private static final int BACKGROUND_COLOR = 0xFF000000;

    private static final ResourceLocation FONT = ResourceLocation.fromNamespaceAndPath(Rattlecomputing.MODID,
            "unscii");
    private static final Style STYLE = Style.EMPTY.withFont(FONT);

    public TextScreen(int x, int y, int charWidth, int charHeight) {
        this.x = x;
        this.y = y;
        this.charHeight = charHeight;
        this.charWidth = charWidth;

        this.width = (charWidth * FONT_WIDTH + 2);
        this.height = (charHeight * FONT_HEIHGT + 2);
        this.screen = new int[charHeight][charWidth];
        clear();
    }

    public void clear() {
        for (int row = 0; row < charHeight; row++) {
            Arrays.fill(screen[row], ' ');
        }
    }

    public void setLine(int row, String text) {
        if (row < 0 || row >= charHeight) return;
        int[] codePoints = text.codePoints().toArray();
        int len = Math.min(codePoints.length, charWidth);
        System.arraycopy(codePoints, 0, screen[row], 0, len);
        Arrays.fill(screen[row], len, charWidth, ' ');
    }

    public void setChar(int row, int col, int codePoint) {
        if (row >= 0 && row < charHeight && col >= 0 && col < charWidth) {
            screen[row][col] = codePoint;
        }
    }

    private int getCharWidth(int codePoint) {
        Font font = Minecraft.getInstance().font;

        int width = font.width(
                Component.literal(toGlyphString(codePoint))
                        .withStyle(STYLE)
        );

        return width > FONT_WIDTH ? 2 : 1;
    }

    private static String toGlyphString(int codePoint) {
        if (!Character.isValidCodePoint(codePoint)) {
            return "�";
        }
        return new String(Character.toChars(codePoint));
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
            int charX = x + 2;

            for (int col = 0; col < charWidth; col++) {
                int codePoint = screen[row][col];

                if (codePoint == ' ') {
                    charX += FONT_WIDTH;
                    continue;
                }

                int charY = y + 1 + row * FONT_HEIHGT;

                Component component = Component.literal(toGlyphString(codePoint))
                        .withStyle(STYLE);

                guiGraphics.drawString(
                        Minecraft.getInstance().font,
                        component,
                        charX,
                        charY,
                        0xFF00FF00,
                        false
                );

                int cellWidth = getCharWidth(codePoint);

                charX += FONT_WIDTH * cellWidth;

                if (cellWidth == 2 && col + 1 < charWidth) {
                    col++;
                }
            }
        }

    }
}

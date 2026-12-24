package ru.bpm140.rattlecomputing.soc;

import com.ibm.icu.lang.UCharacter;
import com.ibm.icu.lang.UProperty;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class TerminalEmulator {
    public static final int ROWS = 25;
    public static final int COLS = 80;

    private enum State { NORMAL, ESC, CSI }

    private static final int SPACE = ' ';
    private final int[][] screen = new int[ROWS][COLS];
    private int cursorRow = 0;
    private int cursorCol = 0;
    private State state = State.NORMAL;
    private final StringBuilder params = new StringBuilder();
    private boolean dirty = false;
    private static final int CONTINUATION = -1;

    public TerminalEmulator() {
        clear();
    }

    public void write(int codePoint) {
        switch (state) {
            case NORMAL -> handleNormal(codePoint);
            case ESC -> handleEsc(codePoint);
            case CSI -> handleCsi(codePoint);
        }
    }

    public void reset() {
        clear();
        state = State.NORMAL;
        params.setLength(0);
        markDirty();
    }

    public List<String> getLines() {
        List<String> lines = new ArrayList<>(ROWS);
        for (int row = 0; row < ROWS; row++) {
            StringBuilder line = new StringBuilder(COLS);
            for (int col = 0; col < COLS; col++) {
                line.appendCodePoint(screen[row][col]);
            }
            lines.add(line.toString());
        }
        return lines;
    }

    public void setScreen(List<String> rows) {
        for (int row = 0; row < ROWS; row++) {
            Arrays.fill(screen[row], SPACE);
            if (row < rows.size()) {
                int col = 0;
                for (int codePoint : rows.get(row).codePoints().toArray()) {
                    if (col >= COLS) {
                        break;
                    }
                    if (Character.isValidCodePoint(codePoint)) {
                        screen[row][col++] = codePoint;
                    }
                }
            }
        }
    }

    public int getCursorRow() {
        return cursorRow;
    }

    public int getCursorCol() {
        return Math.min(cursorCol, COLS - 1);
    }

    public void setCursor(int row, int col) {
        cursorRow = clamp(row, ROWS - 1);
        cursorCol = clamp(col, COLS - 1);
    }

    public boolean isDirty() {
        return dirty;
    }

    public void consumeDirty() {
        dirty = false;
    }

    private void clear() {
        for (int row = 0; row < ROWS; row++) {
            Arrays.fill(screen[row], SPACE);
        }
        cursorRow = 0;
        cursorCol = 0;
    }

    private void handleNormal(int codePoint) {
        if (codePoint == 0x1B) {
            state = State.ESC;
            return;
        }
        switch (codePoint) {
            case '\r' -> {
                cursorCol = 0;
                markDirty();
            }
            case '\n' -> newline();
            case '\b', 127 -> {
                if (cursorCol > 0) {
                    cursorCol--;
                    screen[cursorRow][cursorCol] = SPACE;
                    markDirty();
                }
            }
            default -> {
                if (isPrintable(codePoint)) {
                    putChar(codePoint);
                }
            }
        }
    }

    private void handleEsc(int codePoint) {
        if (codePoint == '[') {
            params.setLength(0);
            state = State.CSI;
        } else {
            state = State.NORMAL;
        }
    }

    private void handleCsi(int codePoint) {
        if (codePoint >= '0' && codePoint <= '9' || codePoint == ';') {
            params.append((char) codePoint);
            return;
        }
        if (codePoint >= 0x40 && codePoint <= 0x7E) {
            dispatch((char) codePoint);
            state = State.NORMAL;
            params.setLength(0);
            return;
        }
        if (codePoint == 0x1B) {
            params.setLength(0);
            state = State.ESC;
        }
    }

    private void dispatch(char finalByte) {
        List<Integer> ps = parseParams(params.toString());

        switch (finalByte) {
            case 'H', 'f' -> {
                int row = ps.size() > 0 ? ps.get(0) : 1;
                int col = ps.size() > 1 ? ps.get(1) : 1;
                cursorRow = clamp(row - 1, ROWS - 1);
                cursorCol = clamp(col - 1, COLS - 1);
            }
            case 'J' -> {
                int mode = ps.size() > 0 ? ps.get(0) : 0;
                if (mode == 2 || mode == 3) {
                    clear();
                }
                markDirty();
            }
            default -> { /* consume and ignore */ }
        }
    }

    private List<Integer> parseParams(String s) {
        List<Integer> result = new ArrayList<>();
        if (s.isEmpty()) {
            return result;
        }
        for (String part : s.split(";", -1)) {
            result.add(part.isEmpty() ? 1 : Integer.parseInt(part, 10));
        }
        return result;
    }

    private void putChar(int codePoint) {
        int width = displayWidth(codePoint);

        if (cursorCol + width > COLS) {
            newline();
        }

        screen[cursorRow][cursorCol] = codePoint;

        if (width == 2) {
            screen[cursorRow][cursorCol + 1] = SPACE;
        }

        cursorCol += width;
        markDirty();
    }

    public static int displayWidth(int codePoint) {
        return isWide(codePoint) ? 2 : 1;
    }

    public static boolean isWide(int codePoint) {
        int width = UCharacter.getIntPropertyValue(
                codePoint,
                UProperty.EAST_ASIAN_WIDTH
        );

        return width == UCharacter.EastAsianWidth.WIDE
                || width == UCharacter.EastAsianWidth.FULLWIDTH;
    }

    private void newline() {
        if (cursorRow == ROWS - 1) {
            for (int row = 1; row < ROWS; row++) {
                System.arraycopy(screen[row], 0, screen[row - 1], 0, COLS);
            }
            Arrays.fill(screen[ROWS - 1], SPACE);
        } else {
            cursorRow++;
        }
        cursorCol = 0;
        markDirty();
    }

    private static boolean isPrintable(int codePoint) {
        return Character.isValidCodePoint(codePoint)
                && !Character.isISOControl(codePoint)
                && !(codePoint >= Character.MIN_SURROGATE && codePoint <= Character.MAX_SURROGATE);
    }

    private void markDirty() {
        dirty = true;
    }

    private static int clamp(int value, int max) {
        return Math.max(0, Math.min(value, max));
    }
}
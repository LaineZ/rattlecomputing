package ru.bpm140.rattlecomputing.soc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class AnsiTerminal {
    public static final int ROWS = 25;
    public static final int COLS = 80;

    private enum State { NORMAL, ESC, CSI }

    private final char[][] screen = new char[ROWS][COLS];
    private int cursorRow = 0;
    private int cursorCol = 0;
    private State state = State.NORMAL;
    private final StringBuilder params = new StringBuilder();
    private boolean dirty = false;

    public AnsiTerminal() {
        clear();
    }

    public void write(char c) {
        switch (state) {
            case NORMAL -> handleNormal(c);
            case ESC -> handleEsc(c);
            case CSI -> handleCsi(c);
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
            lines.add(new String(screen[row]));
        }
        return lines;
    }

    public void setScreen(List<String> rows) {
        for (int row = 0; row < ROWS; row++) {
            Arrays.fill(screen[row], ' ');
            if (row < rows.size()) {
                String text = rows.get(row);
                int len = Math.min(text.length(), COLS);
                for (int col = 0; col < len; col++) {
                    screen[row][col] = text.charAt(col);
                }
            }
        }
    }

    public int getCursorRow() {
        return cursorRow;
    }

    public int getCursorCol() {
        return cursorCol;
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
            Arrays.fill(screen[row], ' ');
        }
        cursorRow = 0;
        cursorCol = 0;
    }

    private void handleNormal(char c) {
        if (c == 0x1B) {
            state = State.ESC;
            return;
        }
        switch (c) {
            case '\r' -> {
                cursorCol = 0;
                markDirty();
            }
            case '\n' -> newline();
            case '\b', 127 -> {
                if (cursorCol > 0) {
                    cursorCol--;
                    screen[cursorRow][cursorCol] = ' ';
                    markDirty();
                }
            }
            default -> {
                if (c >= 32 && c < 127) {
                    putChar(c);
                }
            }
        }
    }

    private void handleEsc(char c) {
        if (c == '[') {
            params.setLength(0);
            state = State.CSI;
        } else {
            state = State.NORMAL;
        }
    }

    private void handleCsi(char c) {
        if (c >= '0' && c <= '9' || c == ';') {
            params.append(c);
            return;
        }
        if (c >= 0x40 && c <= 0x7E) {
            dispatch(c);
            state = State.NORMAL;
            params.setLength(0);
            return;
        }
        if (c == 0x1B) {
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

    private void putChar(char c) {
        screen[cursorRow][cursorCol] = c;
        cursorCol = Math.min(cursorCol + 1, COLS - 1);
        markDirty();
    }

    private void newline() {
        if (cursorRow == ROWS - 1) {
            for (int row = 1; row < ROWS; row++) {
                System.arraycopy(screen[row], 0, screen[row - 1], 0, COLS);
            }
            Arrays.fill(screen[ROWS - 1], ' ');
        } else {
            cursorRow++;
        }
        cursorCol = 0;
        markDirty();
    }

    private void markDirty() {
        dirty = true;
    }

    private static int clamp(int value, int max) {
        return Math.max(0, Math.min(value, max));
    }
}
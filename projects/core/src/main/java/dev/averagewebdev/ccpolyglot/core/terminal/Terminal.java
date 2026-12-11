// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.core.terminal;

import dev.averagewebdev.ccpolyglot.core.util.Colour;
import org.jspecify.annotations.Nullable;

import java.nio.ByteBuffer;

public class Terminal {
    protected static final String BASE_16 = "0123456789abcdef";

    /** The width of a character cell in pixels (the font's), so a terminal is {@code width * CELL_WIDTH} pixels wide. */
    public static final int CELL_WIDTH = 6;
    /** The height of a character cell in pixels. */
    public static final int CELL_HEIGHT = 9;

    protected int width;
    protected int height;
    protected final boolean colour;

    protected int cursorX = 0;
    protected int cursorY = 0;
    protected boolean cursorBlink = false;
    /** Whether a program on this terminal asked for mouse reports, so clicks belong to it (see TerminalEmulator). */
    protected boolean mouseReporting = false;
    /** Whether that program also asked for motion without a button (mode 1003), so the client sends moves. */
    protected boolean mouseMotion = false;
    protected int cursorColour = 0;
    protected int cursorBackgroundColour = 15;

    protected TextBuffer[] text;
    protected TextBuffer[] textColour;
    protected TextBuffer[] backgroundColour;

    protected final Palette palette;

    /**
     * Pixels shown instead of the text (#91), one palette index (0–15) per pixel, row by row, {@code width *
     * CELL_WIDTH} by {@code height * CELL_HEIGHT}; {@code null} while the terminal shows text.
     */
    protected byte @Nullable [] pixels;
    private int pixelVersion;

    private final @Nullable Runnable onChanged;

    public Terminal(int width, int height, boolean colour) {
        this(width, height, colour, null);
    }

    public Terminal(int width, int height, boolean colour, @Nullable Runnable changedCallback) {
        this.width = width;
        this.height = height;
        this.colour = colour;
        palette = new Palette(colour);
        onChanged = changedCallback;

        text = new TextBuffer[height];
        textColour = new TextBuffer[height];
        backgroundColour = new TextBuffer[height];
        for (var i = 0; i < this.height; i++) {
            text[i] = new TextBuffer(' ', this.width);
            textColour[i] = new TextBuffer(BASE_16.charAt(cursorColour), this.width);
            backgroundColour[i] = new TextBuffer(BASE_16.charAt(cursorBackgroundColour), this.width);
        }
    }

    public synchronized void reset() {
        cursorColour = 0;
        cursorBackgroundColour = 15;
        cursorX = 0;
        cursorY = 0;
        cursorBlink = false;
        mouseReporting = false;
        mouseMotion = false;
        pixels = null;
        pixelVersion++;
        clear();
        setChanged();
        palette.resetColours();
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public boolean isColour() {
        return colour;
    }

    public synchronized void resize(int width, int height) {
        if (width == this.width && height == this.height) {
            return;
        }

        var oldHeight = this.height;
        var oldWidth = this.width;
        var oldText = text;
        var oldTextColour = textColour;
        var oldBackgroundColour = backgroundColour;

        this.width = width;
        this.height = height;
        if (pixels != null) setPixels(new byte[pixelWidth() * pixelHeight()]);

        text = new TextBuffer[height];
        textColour = new TextBuffer[height];
        backgroundColour = new TextBuffer[height];
        for (var i = 0; i < this.height; i++) {
            if (i >= oldHeight) {
                text[i] = new TextBuffer(' ', this.width);
                textColour[i] = new TextBuffer(BASE_16.charAt(cursorColour), this.width);
                backgroundColour[i] = new TextBuffer(BASE_16.charAt(cursorBackgroundColour), this.width);
            } else if (this.width == oldWidth) {
                text[i] = oldText[i];
                textColour[i] = oldTextColour[i];
                backgroundColour[i] = oldBackgroundColour[i];
            } else {
                text[i] = new TextBuffer(' ', this.width);
                textColour[i] = new TextBuffer(BASE_16.charAt(cursorColour), this.width);
                backgroundColour[i] = new TextBuffer(BASE_16.charAt(cursorBackgroundColour), this.width);
                text[i].write(oldText[i]);
                textColour[i].write(oldTextColour[i]);
                backgroundColour[i].write(oldBackgroundColour[i]);
            }
        }
        setChanged();
    }

    public void setCursorPos(int x, int y) {
        if (cursorX != x || cursorY != y) {
            cursorX = x;
            cursorY = y;
            setChanged();
        }
    }

    public boolean getMouseReporting() {
        return mouseReporting;
    }

    /**
     * Whether a program asked for mouse reports: the client then sends clicks to it and pastes with the middle button
     * only together with Shift.
     *
     * @param reporting Whether the program wants the mouse.
     */
    public void setMouseReporting(boolean reporting) {
        if (mouseReporting != reporting) {
            mouseReporting = reporting;
            setChanged();
        }
    }

    public boolean getMouseMotion() {
        return mouseMotion;
    }

    /**
     * Whether a program asked for every mouse motion, also without a button held (xterm's any-event tracking, mode
     * 1003): the client then sends where the mouse moves.
     *
     * @param motion Whether the program wants plain motion.
     */
    public void setMouseMotion(boolean motion) {
        if (mouseMotion != motion) {
            mouseMotion = motion;
            setChanged();
        }
    }

    public void setCursorBlink(boolean blink) {
        if (cursorBlink != blink) {
            cursorBlink = blink;
            setChanged();
        }
    }

    public void setTextColour(int colour) {
        if (cursorColour != colour) {
            cursorColour = colour;
            setChanged();
        }
    }

    public void setBackgroundColour(int colour) {
        if (cursorBackgroundColour != colour) {
            cursorBackgroundColour = colour;
            setChanged();
        }
    }

    public int getCursorX() {
        return cursorX;
    }

    public int getCursorY() {
        return cursorY;
    }

    public boolean getCursorBlink() {
        return cursorBlink;
    }

    public int getTextColour() {
        return cursorColour;
    }

    public int getBackgroundColour() {
        return cursorBackgroundColour;
    }

    public Palette getPalette() {
        return palette;
    }

    /** The width in pixels. */
    public int pixelWidth() {
        return width * CELL_WIDTH;
    }

    /** The height in pixels. */
    public int pixelHeight() {
        return height * CELL_HEIGHT;
    }

    /**
     * The pixels shown instead of the text, or {@code null} if the terminal shows text. The array is the terminal's
     * own: read it while holding the terminal's lock and do not change it.
     *
     * @return The palette indices, row by row.
     */
    public synchronized byte @Nullable [] getPixels() {
        return pixels;
    }

    /**
     * Show pixels instead of the text, or the text again.
     *
     * @param pixels The palette indices ({@link #pixelWidth()} by {@link #pixelHeight()}, row by row), which the
     *               terminal keeps; {@code null} to show the text.
     */
    public synchronized void setPixels(byte @Nullable [] pixels) {
        if (pixels != null && pixels.length != pixelWidth() * pixelHeight()) {
            throw new IllegalArgumentException("expected " + pixelWidth() * pixelHeight() + " pixels, got " + pixels.length);
        }
        if (pixels == null && this.pixels == null) return;
        this.pixels = pixels;
        pixelVersion++;
        setChanged();
    }

    /** Counts the calls of {@link #setPixels}, so a renderer knows when to redraw. */
    public synchronized int getPixelVersion() {
        return pixelVersion;
    }

    public synchronized void blit(ByteBuffer text, ByteBuffer textColour, ByteBuffer backgroundColour) {
        var x = cursorX;
        var y = cursorY;
        if (y >= 0 && y < height) {
            this.text[y].write(text, x);
            this.textColour[y].write(textColour, x);
            this.backgroundColour[y].write(backgroundColour, x);
            setChanged();
        }
    }

    public synchronized void write(String text) {
        var x = cursorX;
        var y = cursorY;
        if (y >= 0 && y < height) {
            this.text[y].write(text, x);
            textColour[y].fill(BASE_16.charAt(cursorColour), x, x + text.length());
            backgroundColour[y].fill(BASE_16.charAt(cursorBackgroundColour), x, x + text.length());
            setChanged();
        }
    }

    public synchronized void scroll(int yDiff) {
        scroll(yDiff, 0, height - 1);
    }

    /**
     * Scroll rows {@code top} to {@code bottom} (inclusive) by {@code yDiff} rows: up when positive, down when negative.
     * The rows that come in are blank in the current colours; the rows outside stay.
     *
     * @param yDiff  How far to scroll.
     * @param top    The first row of the region.
     * @param bottom The last row of the region.
     */
    public synchronized void scroll(int yDiff, int top, int bottom) {
        if (yDiff == 0 || top < 0 || bottom >= height || top > bottom) return;
        var rows = bottom - top + 1;
        var newText = new TextBuffer[rows];
        var newTextColour = new TextBuffer[rows];
        var newBackgroundColour = new TextBuffer[rows];
        for (var y = 0; y < rows; y++) {
            var oldY = y + yDiff;
            if (oldY >= 0 && oldY < rows) {
                newText[y] = text[top + oldY];
                newTextColour[y] = textColour[top + oldY];
                newBackgroundColour[y] = backgroundColour[top + oldY];
            } else {
                newText[y] = new TextBuffer(' ', width);
                newTextColour[y] = new TextBuffer(BASE_16.charAt(cursorColour), width);
                newBackgroundColour[y] = new TextBuffer(BASE_16.charAt(cursorBackgroundColour), width);
            }
        }
        System.arraycopy(newText, 0, text, top, rows);
        System.arraycopy(newTextColour, 0, textColour, top, rows);
        System.arraycopy(newBackgroundColour, 0, backgroundColour, top, rows);
        setChanged();
    }

    public synchronized void clear() {
        for (var y = 0; y < height; y++) {
            text[y].fill(' ');
            textColour[y].fill(BASE_16.charAt(cursorColour));
            backgroundColour[y].fill(BASE_16.charAt(cursorBackgroundColour));
        }
        setChanged();
    }

    public synchronized void clearLine() {
        var y = cursorY;
        if (y >= 0 && y < height) {
            text[y].fill(' ');
            textColour[y].fill(BASE_16.charAt(cursorColour));
            backgroundColour[y].fill(BASE_16.charAt(cursorBackgroundColour));
            setChanged();
        }
    }

    public synchronized TextBuffer getLine(int y) {
        return text[y];
    }

    public synchronized void setLine(int y, String text, String textColour, String backgroundColour) {
        this.text[y].write(text);
        this.textColour[y].write(textColour);
        this.backgroundColour[y].write(backgroundColour);
        setChanged();
    }

    public synchronized TextBuffer getTextColourLine(int y) {
        return textColour[y];
    }

    public synchronized TextBuffer getBackgroundColourLine(int y) {
        return backgroundColour[y];
    }

    public final void setChanged() {
        if (onChanged != null) onChanged.run();
    }

    public static int getColour(char c, Colour def) {
        if (c >= '0' && c <= '9') return c - '0';
        if (c >= 'a' && c <= 'f') return c - 'a' + 10;
        if (c >= 'A' && c <= 'F') return c - 'A' + 10;
        return 15 - def.ordinal();
    }
}

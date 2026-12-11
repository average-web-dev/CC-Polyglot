// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.peripheral.printer;

import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.scripting.Coerced;
import dev.averagewebdev.ccpolyglot.api.scripting.Outcome;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Index;
import dev.averagewebdev.ccpolyglot.core.terminal.Terminal;
import dev.averagewebdev.ccpolyglot.core.util.StringUtil;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * The printer peripheral allows printing text onto pages. These pages can then be crafted together into printed pages
 * or books.
 * <p>
 * Printers require ink (one of the coloured dyes) and paper in order to function. Once loaded, a new page can be
 * started with {@link #newPage()}. Then the printer can be used similarly to a normal terminal; {@linkplain
 * #write(Coerced) text can be written}, and {@linkplain #setCursorPos(int, int) the cursor moved}. Once all text has
 * been printed, {@link #endPage()} should be called to finally print the page.
 * <p>
 * A printer that cannot do what it is asked throws an {@code Error} with a {@code code}: {@code ERR_PRINTER_NO_INK},
 * {@code ERR_PRINTER_NO_PAPER}, {@code ERR_PRINTER_FULL} (the output tray is full) or {@code ERR_PRINTER_NO_PAGE} (no
 * page was started).
 * <p>
 * ## Recipes
 * <div class="recipe-container">
 *     <mc-recipe recipe="cc_polyglot:printer"></mc-recipe>
 *     <mc-recipe recipe="cc_polyglot:printed_pages"></mc-recipe>
 *     <mc-recipe recipe="cc_polyglot:printed_book"></mc-recipe>
 * </div>
 *
 * @cc.usage Print a page titled "Hello" with a small message on it.
 *
 * <pre>{@code
 * import peripheral from 'peripheral';
 *
 * const [printer] = peripheral.find('printer');
 *
 * // Start a new page: throws ERR_PRINTER_NO_INK, ERR_PRINTER_NO_PAPER or ERR_PRINTER_FULL.
 * printer.newPage();
 *
 * // Write to the page
 * printer.setPageTitle('Hello');
 * printer.write('This is my first page');
 * printer.setCursorPos(0, 2);
 * printer.write('This is two lines below.');
 *
 * // And finally print the page! Throws ERR_PRINTER_FULL if the output tray is full.
 * printer.endPage();
 * }</pre>
 * @cc.module printer
 * @cc.see cc.strings.wrap To wrap text before printing it.
 */
public class PrinterPeripheral implements IPeripheral {
    /** The printer has no ink. */
    public static final String NO_INK = "ERR_PRINTER_NO_INK";
    /** The printer has no paper. */
    public static final String NO_PAPER = "ERR_PRINTER_NO_PAPER";
    /** The output tray is full. */
    public static final String FULL = "ERR_PRINTER_FULL";
    /** No page has been started. */
    public static final String NO_PAGE = "ERR_PRINTER_NO_PAGE";

    /** A cursor position on a page. Coordinates are 0-based, so {@code (0, 0)} is the top-left cell. */
    public record CursorPosition(@Index int x, @Index int y) {
    }

    /** The size of a page, in characters. */
    public record PageSize(int width, int height) {
    }

    private final PrinterBlockEntity printer;

    public PrinterPeripheral(PrinterBlockEntity printer) {
        this.printer = printer;
    }

    @Override
    public String getType() {
        return "printer";
    }

    // FIXME: There's a theoretical race condition here between getCurrentPage and then using the page. Ideally
    //  we'd lock on the page, consume it, and unlock.

    // FIXME: None of our page modification functions actually mark the tile as dirty, so the page may not be
    //  persisted correctly.

    /**
     * Writes text to the current page.
     *
     * @param textA The value to write to the page.
     * @throws ScriptException If any values couldn't be converted to a string, or if no page is started.
     */
    @ScriptFunction
    public final void write(Coerced<String> textA) throws ScriptException {
        var text = textA.value();
        var page = getCurrentPage();
        page.write(text);
        page.setCursorPos(page.getCursorX() + text.length(), page.getCursorY());
    }

    /**
     * Returns the current position of the cursor on the page.
     *
     * @return The position of the cursor. Coordinates are 0-based.
     * @throws ScriptException If a page isn't being printed.
     */
    @ScriptFunction
    public final CursorPosition getCursorPos() throws ScriptException {
        var page = getCurrentPage();
        return new CursorPosition(page.getCursorX(), page.getCursorY());
    }

    /**
     * Sets the position of the cursor on the page.
     *
     * @param pos The position to move the cursor to, as returned by {@link #getCursorPos}.
     * @throws ScriptException If a page isn't being printed.
     */
    @ScriptFunction
    public final void setCursorPos(CursorPosition pos) throws ScriptException {
        var page = getCurrentPage();
        page.setCursorPos(pos.x(), pos.y());
    }

    /**
     * Returns the size of the current page.
     *
     * @return The size of the page, in characters.
     * @throws ScriptException If a page isn't being printed.
     */
    @ScriptFunction
    public final PageSize getPageSize() throws ScriptException {
        var page = getCurrentPage();
        return new PageSize(page.getWidth(), page.getHeight());
    }

    /**
     * Starts printing a new page.
     *
     * @return {@code true} once the page is started.
     * @throws ScriptException {@code ERR_PRINTER_NO_INK}, {@code ERR_PRINTER_NO_PAPER}, or {@code ERR_PRINTER_FULL}
     *                         if the page being printed could not be output first.
     */
    @ScriptFunction(mainThread = true)
    public final Outcome<Boolean> newPage() throws ScriptException {
        printer.startNewPage();
        return Outcome.done(true);
    }

    /**
     * Finalizes printing of the current page and outputs it to the tray.
     *
     * @return {@code true} once the page is output.
     * @throws ScriptException {@code ERR_PRINTER_NO_PAGE} if a page isn't being printed, {@code ERR_PRINTER_FULL} if
     *                         the output tray is full.
     */
    @ScriptFunction(mainThread = true)
    public final Outcome<Boolean> endPage() throws ScriptException {
        printer.endCurrentPage();
        return Outcome.done(true);
    }

    /**
     * Sets the title of the current page.
     *
     * @param title The title to set for the page.
     * @throws ScriptException If a page isn't being printed.
     */
    @ScriptFunction
    public final void setPageTitle(Optional<String> title) throws ScriptException {
        getCurrentPage();
        printer.setPageTitle(title.map(StringUtil::normaliseLabel).orElse(""));
    }

    /**
     * Returns the amount of ink left in the printer.
     *
     * @return The amount of ink available to print with.
     */
    @ScriptFunction
    public final int getInkLevel() {
        return printer.getInkLevel();
    }

    /**
     * Returns the amount of paper left in the printer.
     *
     * @return The amount of paper available to print with.
     */
    @ScriptFunction
    public final int getPaperLevel() {
        return printer.getPaperLevel();
    }

    @Override
    public boolean equals(@Nullable IPeripheral other) {
        return this == other || (other instanceof PrinterPeripheral otherPrinter && otherPrinter.printer == printer);
    }

    @Override
    public Object getTarget() {
        return printer;
    }

    private Terminal getCurrentPage() throws ScriptException {
        var currentPage = printer.getCurrentPage();
        if (currentPage == null) throw ScriptError.state(NO_PAGE, "Page not started").exception();
        return currentPage;
    }
}

interface PrinterPeripheral extends IPeripheral {
    type: 'printer';
    /** Writes text to the current page. */
    write(text: string): void;
    /** Returns the current position of the cursor on the page. */
    getCursorPos(): CursorPosition;
    /** Sets the position of the cursor on the page. */
    setCursorPos(pos: CursorPosition): void;
    /** Returns the size of the current page. */
    getPageSize(): PageSize;
    /** Starts printing a new page. */
    newPage(): boolean;
    /** Finalizes printing of the current page and outputs it to the tray. */
    endPage(): boolean;
    /** Sets the title of the current page. */
    setPageTitle(title?: string): void;
    /** Returns the amount of ink left in the printer. */
    getInkLevel(): number;
    /** Returns the amount of paper left in the printer. */
    getPaperLevel(): number;
}

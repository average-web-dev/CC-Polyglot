interface FramebufferHandle {
    /** The size of the framebuffer. */
    getSize(): FramebufferSize;
    /** Whether the display shows colours (otherwise every colour shows as grey). */
    isColor(): boolean;
    /** Whether the framebuffer is still open. */
    isOpen(): boolean;
    /** Copy a rectangle of pixels onto the display, clipped to it. */
    setPixels(x: number, y: number, width: number, height: number, pixels: string | ArrayBufferView | ArrayBuffer, stride?: number): void;
    /** Read a rectangle of pixels; pixels outside the display read as 0. */
    getPixels(x: number, y: number, width: number, height: number): Uint8Array;
    /** Fill a rectangle of pixels with one colour, clipped to the display. */
    fill(x: number, y: number, width: number, height: number, color: number): void;
    /** Fill the whole framebuffer with one colour. */
    clear(color?: number): void;
    /** The display's font, to draw text into pixels: 9 bytes per character (0\u2013255), one per row from the top, bit 1 << x set where column x (0\u20135, from the left) is drawn. */
    getFont(): Uint8Array;
    /** The colour a colour index shows on the display while the framebuffer is open (the TTY's palette when it was opened, until changed). */
    getPaletteColor(index: number): number;
    /** Change the colour a colour index shows while the framebuffer is open; the TTY's palette is not changed. */
    setPaletteColor(index: number, color: number): void;
    /** Give every colour index its default colour. */
    resetPalette(): void;
    /** Give the display back to the TTY, which shows what was written to it meanwhile. */
    close(): void;
}

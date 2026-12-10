/** `FramebufferHandle` as returned through a `/promises` module: every method returns a promise. */
interface FramebufferHandlePromises {
    /** The size of the framebuffer. */
    getSize(): Promise<FramebufferSize>;
    /** Whether the display shows colours (otherwise every colour shows as grey). */
    isColor(): Promise<boolean>;
    /** Whether the framebuffer is still open. */
    isOpen(): Promise<boolean>;
    /** Copy a rectangle of pixels onto the display, clipped to it. */
    setPixels(x: number, y: number, width: number, height: number, pixels: string | ArrayBufferView | ArrayBuffer, stride?: number): Promise<void>;
    /** Read a rectangle of pixels; pixels outside the display read as 0. */
    getPixels(x: number, y: number, width: number, height: number): Promise<Uint8Array>;
    /** Fill a rectangle of pixels with one colour, clipped to the display. */
    fill(x: number, y: number, width: number, height: number, color: number): Promise<void>;
    /** Fill the whole framebuffer with one colour. */
    clear(color?: number): Promise<void>;
    /** The display's font, to draw text into pixels: 9 bytes per character (0\u2013255), one per row from the top, bit 1 << x set where column x (0\u20135, from the left) is drawn. */
    getFont(): Promise<Uint8Array>;
    /** The colour a colour index shows on the display while the framebuffer is open (the TTY's palette when it was opened, until changed). */
    getPaletteColor(index: number): Promise<number>;
    /** Change the colour a colour index shows while the framebuffer is open; the TTY's palette is not changed. */
    setPaletteColor(index: number, color: number): Promise<void>;
    /** Give every colour index its default colour. */
    resetPalette(): Promise<void>;
    /** Give the display back to the TTY, which shows what was written to it meanwhile. */
    close(): Promise<void>;
}

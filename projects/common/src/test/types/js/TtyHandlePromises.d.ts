/** `TtyHandle` as returned through a `/promises` module: every method returns a promise. */
interface TtyHandlePromises {
    /** The id of this TTY. */
    getId(): Promise<number>;
    /** What programs read; writing to it is like typing. */
    getStdin(): Promise<PipeHandlePromises>;
    /** What programs write. */
    getStdout(): Promise<PipeHandlePromises>;
    /** What programs write as errors. */
    getStderr(): Promise<PipeHandlePromises>;
    /** Whether the TTY is in raw mode (input is passed through as typed) rather than cooked mode (line editing and echo). */
    isRaw(): Promise<boolean>;
    /** Switch raw mode on or off. */
    setRaw(raw: boolean): Promise<void>;
    /** The size of the TTY. */
    getSize(): Promise<TtySize>;
    /** Whether the device showing this TTY shows colours (virtual TTYs do). */
    isColor(): Promise<boolean>;
    /** The cursor column of the device showing this TTY. */
    getCursorColumn(): Promise<number | undefined>;
    /** The escape sequences that switch on the modes programs asked the device showing this TTY for and that are on now (alternate screen, mouse reports, bracketed paste): job control saves them when a program is stopped and writes them again when it continues. */
    getModes(): Promise<string | undefined>;
    /** Whether the device showing this TTY reports the mouse in pixels (SGR-Pixels, ESC [ ? 1016 h): the coordinates of its mouse reports are then pixels of its framebuffer grid (6 × 9 per cell), not cells. */
    isMousePixels(): Promise<boolean>;
    /** The colour the device showing this TTY uses for a colour index (what ESC ] 4 set, else the default). */
    getPaletteColor(index: number): Promise<number | undefined>;
    /** Change the size of a virtual TTY. */
    setSize(columns: number, rows: number): Promise<void>;
    /** Whether the size can be changed with setSize. */
    isResizable(): Promise<boolean>;
    /** Whether the device showing this TTY has a display a program can draw on directly (openFramebuffer): screen consoles and monitors do, virtual TTYs do not. */
    hasFramebuffer(): Promise<boolean>;
    /** Take the display of the device showing this TTY for direct drawing (#91), until the framebuffer is closed or the calling process ends. */
    openFramebuffer(): Promise<FramebufferHandlePromises>;
}

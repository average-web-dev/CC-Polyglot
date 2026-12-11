/** The size of a framebuffer: width × height pixels, columns × rows character cells of 6 × 9 pixels. */
interface FramebufferSize {
    /** The width in pixels. */
    width: number;
    /** The height in pixels. */
    height: number;
    /** The width in characters. */
    columns: number;
    /** The height in characters. */
    rows: number;
}

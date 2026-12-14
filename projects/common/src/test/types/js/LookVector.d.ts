/** A way from the player's eyes, in blocks: east is x, up y, south z. */
interface LookVector {
    /** The blocks to the east (west when negative). */
    x: number;
    /** The blocks up (down when negative). */
    y: number;
    /** The blocks to the south (north when negative). */
    z: number;
}

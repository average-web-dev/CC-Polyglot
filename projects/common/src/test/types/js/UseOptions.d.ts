/** Options for use, useUp and useDown. */
interface UseOptions {
    /**
     * Click while sneaking: the block's own interaction is skipped, so the item is used on it instead (place a block
     * against a chest rather than open it). Defaults to false.
     */
    sneak?: boolean;
    /**
     * How long to hold the item in use, from 1 to 200 ticks. Defaults to what the item needs: a brush brushes until the
     * block is done, a shield, spyglass or goat horn is held for 1 tick, anything else for its use time. The call
     * returns when the turtle lets go.
     */
    ticks?: number;
    /**
     * When the use places a sign, write this on its front, as a player would: lines split at \n, at most four of 15
     * characters; one or two lines are centred.
     */
    text?: string;
    /**
     * Use the item as if the turtle looked this way, like a player looking in that direction: any vector but the zero
     * vector (e.g. Vector.EAST, or { x: 1, y: 0, z: -1 } for north-east). The block decides what that means, as for a
     * player: a furnace faces back at the turtle, stairs face away, a standing sign turns in 16 steps. The block
     * clicked stays the one in front (or above, below). Defaults to where the turtle looks (forwards, or up / down).
     */
    look?: DirectionVector;
}

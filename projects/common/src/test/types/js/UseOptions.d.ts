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
}

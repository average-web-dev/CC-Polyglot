/** Options for dig, digUp and digDown. */
interface DigOptions {
    /**
     * Break whatever a player could break by hand, as a player does, even with an item that does not harvest the block
     * (its drops are then lost, as for a player). Defaults to false.
     */
    force?: boolean;
}

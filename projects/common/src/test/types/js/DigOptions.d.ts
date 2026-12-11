/** Options for dig, digUp and digDown. */
interface DigOptions {
    /**
     * With a mechanical hand: break whatever a player could break by hand, as a player does, even with an item that
     * does not harvest the block (its drops are then lost, as for a player). Defaults to false. Without a hand, a
     * forced dig fails.
     */
    force?: boolean;
}

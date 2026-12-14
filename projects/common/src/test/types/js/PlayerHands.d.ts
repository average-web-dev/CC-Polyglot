/** The slots of a player's hands. */
interface PlayerHands {
    /** The main hand: the selected hotbar slot. Counts from 0. */
    main: number;
    /** The offhand (always 40, 41 in Lua). Counts from 0. */
    off: number;
    /** The slot the pocket computer is in. Counts from 0. */
    pocket: number;
}

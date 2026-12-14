/** The block an item places: minecraft:redstone_wire for redstone dust. */
interface ItemBlock {
    /** The block's id. */
    name: string;
    /** Whether the block falls when nothing holds it up (sand, gravel, concrete powder, anvils). */
    falls: boolean;
}

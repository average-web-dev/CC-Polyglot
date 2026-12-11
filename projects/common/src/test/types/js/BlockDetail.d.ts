/** Information about a block in the world (turtle.inspect(), commands.getBlockInfo()). */
interface BlockDetail {
    /** The block id, e.g. "minecraft:oak_log". */
    name: string;
    /** The block state's properties, e.g. { axis: "x" }: strings, numbers or booleans. */
    state: Record<string, unknown>;
    /** Every tag id the block has; only in the full details. */
    tags?: Set<string>;
    /** The block's map colour, if it has one; only in the full details. */
    mapColor?: number;
    /** The same as mapColor. */
    mapColour?: number;
    /** Fields added by other mods' detail providers. */
    [field: string]: unknown;
}

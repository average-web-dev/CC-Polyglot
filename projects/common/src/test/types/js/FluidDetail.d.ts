/** Full information about a fluid. */
interface FluidDetail {
    /** The fluid id, e.g. "minecraft:water". */
    name: string;
    /** The amount of fluid, in millibuckets. */
    amount: number;
    /** Every tag id the fluid has. */
    tags: Set<string>;
    /** Fields added by other mods' detail providers. */
    [field: string]: unknown;
}

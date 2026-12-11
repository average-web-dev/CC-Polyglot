/** Basic information about a fluid, as fluid storage tanks() returns it. */
interface FluidBasicDetail {
    /** The fluid id, e.g. "minecraft:water". */
    name: string;
    /** The amount of fluid, in millibuckets. */
    amount: number;
    /** Fields added by other mods' detail providers. */
    [field: string]: unknown;
}

/** The limits of a fluid storage for one fluid. */
interface FluidLimits {
    /** The fluid these limits are for, or null if the storage is empty and none was given. */
    fluid: string | null;
    /** Whether fluids may be inserted at all. */
    canInsert: boolean;
    /** Whether fluids may be extracted at all. */
    canExtract: boolean;
    /** The amount of the fluid one transfer would insert now, in millibuckets. */
    maxInsert: number;
    /** The amount of the fluid one transfer would extract now, in millibuckets. */
    maxExtract: number;
}

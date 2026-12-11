/** The limits of an energy storage. */
interface EnergyLimits {
    /** Whether energy may be inserted at all. */
    canInsert: boolean;
    /** Whether energy may be extracted at all. */
    canExtract: boolean;
    /** The energy one transfer would insert now. */
    maxInsert: number;
    /** The energy one transfer would extract now. */
    maxExtract: number;
}

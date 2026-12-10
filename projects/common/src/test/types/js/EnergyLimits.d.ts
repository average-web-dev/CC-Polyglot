/** The limits of an energy storage. */
interface EnergyLimits {
    canInsert: boolean;
    canExtract: boolean;
    maxInsert: number;
    maxExtract: number;
}

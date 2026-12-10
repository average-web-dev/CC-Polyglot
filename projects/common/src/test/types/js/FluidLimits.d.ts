/** The limits of a fluid storage for one fluid. */
interface FluidLimits {
    fluid: string | null;
    canInsert: boolean;
    canExtract: boolean;
    maxInsert: number;
    maxExtract: number;
}

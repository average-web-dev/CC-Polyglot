/** A tank of a fluid storage. */
interface TankInfo {
    /** The fluid's id, or null for an empty tank. */
    name: string | null;
    /** The amount in millibuckets. */
    amount: number;
    /** The tank's capacity in millibuckets. */
    capacity: number;
}

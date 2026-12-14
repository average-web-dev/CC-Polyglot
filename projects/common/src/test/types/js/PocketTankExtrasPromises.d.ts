/** `PocketTankExtras` as returned through a `/promises` module: every method returns a promise. */
interface PocketTankExtrasPromises {
    /** Pump fluid in from what the player looks at, as an empty bucket would: a tank or cauldron, or a source block of the world (a whole bucket, 1000 mB, which needs room for 1000 mB). */
    pump(limit?: number): Promise<number>;
    /** Pour fluid out into what the player looks at, as a full bucket would: into a tank or cauldron, or as a source block into the world (a whole bucket, 1000 mB: into the block looked at if it can be waterlogged, else in front of its face; water evaporates in the Nether). */
    pour(limit?: number, fluid?: string): Promise<number>;
}

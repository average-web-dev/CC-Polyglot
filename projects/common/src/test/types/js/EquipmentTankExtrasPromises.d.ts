/** `EquipmentTankExtras` as returned through a `/promises` module: every method returns a promise. */
interface EquipmentTankExtrasPromises {
    /** Pump fluid in from the block in front of the turtle: a tank or cauldron, or a source block of the world (a whole bucket, 1000 mB, which needs room for 1000 mB). */
    pump(limit?: number): Promise<number>;
    /** Pump fluid in from the block above the turtle. */
    pumpUp(limit?: number): Promise<number>;
    /** Pump fluid in from the block below the turtle. */
    pumpDown(limit?: number): Promise<number>;
    /** Pour fluid out into the block in front of the turtle: into a tank or cauldron, or as a source block into the world (a whole bucket, 1000 mB, following the rules of a bucket: it waterlogs, and water evaporates in the Nether). */
    pour(limit?: number, fluid?: string): Promise<number>;
    /** Pour fluid out into the block above the turtle. */
    pourUp(limit?: number, fluid?: string): Promise<number>;
    /** Pour fluid out into the block below the turtle. */
    pourDown(limit?: number, fluid?: string): Promise<number>;
    /** Fill an item in the turtle's inventory from this tank: an empty bucket becomes a water bucket, an item tank takes what fits. */
    fill(slot?: number, limit?: number): Promise<number>;
    /** Drain an item in the turtle's inventory into this tank: a water bucket becomes an empty bucket. */
    drain(slot?: number, limit?: number): Promise<number>;
    /** Burn fluid from this tank in the turtle's burner, as one flame: the fluid is drained at once, as a bucket in the burner burns, and its energy comes in over time at the turtle's burn rate. */
    burn(mb?: number, fluid?: string): Promise<number>;
    /** Let this tank feed the turtle's burner, or stop it. */
    feedBurner(on: boolean): Promise<void>;
}

/** `EquipmentFluidExchange` as returned through a `/promises` module: every method returns a promise. */
interface EquipmentFluidExchangePromises {
    /** Set how much fluid (mB/t) a block on a side of the turtle may put into this tank. */
    setFillRate(side: ComputerSide, rate: number): Promise<void>;
    /** Get how much fluid (mB/t) a block on a side of the turtle may put into this tank. */
    getFillRate(side: ComputerSide): Promise<number>;
    /** Set how much fluid (mB/t) a block on a side of the turtle may take out of this tank. */
    setDrainRate(side: ComputerSide, rate: number): Promise<void>;
    /** Get how much fluid (mB/t) a block on a side of the turtle may take out of this tank. */
    getDrainRate(side: ComputerSide): Promise<number>;
    /** Get the server's maximum fill rate (mB/t): a higher fill rate is capped to it. */
    getMaxFillRate(): Promise<number>;
    /** Get the server's maximum drain rate (mB/t): a higher drain rate is capped to it. */
    getMaxDrainRate(): Promise<number>;
    /** Move fluid from this tank into the block on a side of the turtle (a tank, a machine). */
    transferFluid(side: ComputerSide, amount?: number, fluid?: string): Promise<number>;
    /** Move fluid from the block on a side of the turtle into this tank. */
    absorbFluid(side: ComputerSide, amount?: number, fluid?: string): Promise<number>;
}

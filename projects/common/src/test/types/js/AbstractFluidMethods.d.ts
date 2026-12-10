interface AbstractFluidMethods {
    /** Get all "tanks" in this fluid storage. */
    tanks(): Record<number, FluidBasicDetail>;
    /** Get every tank of this fluid storage, empty ones included, in order (the first entry is tank 1 of tanks). */
    getTanks(): TankInfo[];
    /** Get the capacity of all tanks together. */
    getCapacity(): number;
    /** Get what this storage allows for a fluid: whether fluids may go in and out at all, and how much of the fluid one transfer would move right now. */
    getFluidLimits(fluidName?: string): FluidLimits;
    /** Move a fluid from one fluid container to another connected one. */
    pushFluid(toName: string, limit?: number, fluidName?: string): number;
    /** Move a fluid from a connected fluid container into this one. */
    pullFluid(fromName: string, limit?: number, fluidName?: string): number;
}

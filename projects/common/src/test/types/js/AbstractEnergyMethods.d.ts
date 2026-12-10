interface AbstractEnergyMethods {
    /** Get the energy of this block. */
    getEnergy(): number;
    /** Get the maximum amount of energy this block can store. */
    getEnergyCapacity(): number;
    /** Get what this storage allows: whether energy may go in and out at all, and how much one transfer would move right now (as far as the free space and the stored energy allow). */
    getEnergyLimits(): EnergyLimits;
    /** Move energy from this storage to another connected one. */
    pushEnergy(toName: string, limit?: number): number;
    /** Move energy from another connected storage into this one. */
    pullEnergy(fromName: string, limit?: number): number;
}

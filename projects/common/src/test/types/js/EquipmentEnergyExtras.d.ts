interface EquipmentEnergyExtras {
    /** Charge the turtle from the equipped item, at most the turtle's getMaxChargeRate() in one call. */
    pushEnergyToTurtle(limit?: number): number;
    /** Charge the equipped item from the turtle's energy, at most the turtle's getMaxDischargeRate() in one call. */
    pullEnergyFromTurtle(limit?: number): number;
}

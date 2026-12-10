interface EquipmentEnergyExtras {
    /** Charge the turtle from the equipped item. */
    pushEnergyToTurtle(limit?: number): number;
    /** Charge the equipped item from the turtle's energy. */
    pullEnergyFromTurtle(limit?: number): number;
}

/** `EquipmentEnergyExtras` as returned through a `/promises` module: every method returns a promise. */
interface EquipmentEnergyExtrasPromises {
    /** Charge the turtle from the equipped item. */
    pushEnergyToTurtle(limit?: number): Promise<number>;
    /** Charge the equipped item from the turtle's energy. */
    pullEnergyFromTurtle(limit?: number): Promise<number>;
}

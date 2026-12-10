interface CompassPeripheral extends IPeripheral {
    type: 'compass';
    /** Where the compass points, as a direction of length 1 (never a position or a distance). */
    getTarget(): DirectionVector | null;
}

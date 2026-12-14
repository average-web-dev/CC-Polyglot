interface PocketChargerPeripheral extends IPeripheral {
    type: 'charger';
    /** Charge an item of the carrying player from the pocket computer's energy item. */
    chargePlayerItem(slot: number, limit?: number): number;
    /** Take energy from an item of the carrying player into the pocket computer's energy item. */
    dischargePlayerItem(slot: number, limit?: number): number;
    /** Charge the items in the carrying player's hands every tick, as much as they and the pocket computer's energy item allow. */
    setAutoCharge(enabled: boolean): void;
    /** Whether the items in the carrying player's hands are charged every tick. */
    isAutoCharge(): boolean;
}

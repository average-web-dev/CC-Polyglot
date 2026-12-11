interface ComputerPeripheral extends IPeripheral {
    type: 'computer';
    /** Turn the other computer on. */
    turnOn(): void;
    /** Shutdown the other computer. */
    shutdown(): void;
    /** Reboot or turn on the other computer. */
    reboot(): void;
    /** Get the other computer's ID. */
    getID(): number;
    /** Determine if the other computer is on. */
    isOn(): boolean;
    /** Get the other computer's label. */
    getLabel(): string | null;
}

interface CommandBlockPeripheral extends IPeripheral {
    type: 'command';
    /** Get the command this command block will run. */
    getCommand(): string;
    /** Set the command block's command. */
    setCommand(command: string): void;
    /** Execute the command block once. */
    runCommand(): boolean;
}

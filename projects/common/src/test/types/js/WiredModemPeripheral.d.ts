interface WiredModemPeripheral extends IPeripheral {
    type: 'modem';
    /** Returns the network name of the current computer, if the modem is on. */
    getNameLocal(): string | null;
    /** Open a channel on a modem. */
    open(channel: number): void;
    /** Check if a channel is open. */
    isOpen(channel: number): boolean;
    /** Close an open channel, meaning it will no longer receive messages. */
    close(channel: number): void;
    /** Close all open channels. */
    closeAll(): void;
    /** Sends a modem message on a certain channel. */
    transmit(channel: number, replyChannel: number, payload: unknown): void;
    /** Determine if this is a wired or wireless modem. */
    isWireless(): boolean;
}

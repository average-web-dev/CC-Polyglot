interface MonitorPeripheral extends IPeripheral {
    type: 'monitor';
    /** Set the scale of this monitor. */
    setTextScale(scale: number): void;
    /** Get the monitor's current text scale. */
    getTextScale(): number;
    /** The TTY of this monitor: text and ANSI escape sequences written to its stdout appear on the monitor, and touches arrive in its stdin as mouse input once a program asks for it (ESC [ ? 1000 h). */
    getTty(): TtyHandle;
}

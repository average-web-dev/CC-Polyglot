interface SystemAPI {
    /** Starts a timer that will run for the specified number of seconds. */
    startTimer(time: number): number;
    /** Cancels a timer previously started with startTimer. */
    cancelTimer(token: number): void;
    /** Sets an alarm that will fire at the specified in-game time. */
    setAlarm(time: number): number;
    /** Cancels an alarm previously started with setAlarm. */
    cancelAlarm(token: number): void;
    /** Shuts down the computer immediately. */
    shutdown(): void;
    /** Reboots the computer immediately. */
    reboot(): void;
    /** Describes the environment the computer runs in: the mod and Minecraft version (e.g. */
    getHost(): string;
    /** Returns the ID of the computer. */
    getComputerID(): number;
    /** Returns the ID of the computer. */
    computerID(): number;
    /** Returns the label of the computer, or null if none is set. */
    getComputerLabel(): string | null;
    /** Returns the label of the computer, or null if none is set. */
    computerLabel(): string | null;
    /** Set the label of this computer. */
    setComputerLabel(label?: string): void;
    /** The JavaScript engine of this computer: the one it runs on, the one chosen for its next boots and the server's default. */
    getEngine(): EngineInfo;
    /** Choose the JavaScript engine this computer boots with from its next boot on (reboot). */
    setEngine(engine?: 'graaljs' | 'default' | null): void;
    /** Returns the number of seconds that the computer has been running. */
    clock(): number;
    /** Returns the current time depending on the string passed in. */
    time(locale?: string): number;
    /** Returns the day depending on the locale specified. */
    day(locale?: string): number;
    /** Returns the number of milliseconds since an epoch depending on the locale. */
    epoch(locale?: string): number;
    /** Pauses execution for the given number of game ticks (1 tick = 0.05 s). */
    sleep(ticks: number): void;
    /** Yield the current task, letting other queued work run before resuming on the next tick. */
    yield(): void;
}
/** Meant for ROM library code (`/rom/lib`); programs use the public module around it. */
declare function require(id: "internal/system"): SystemAPI;
declare module "internal/system" { const system: SystemAPI; export = system; }

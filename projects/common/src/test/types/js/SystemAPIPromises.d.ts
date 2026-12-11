/** The `internal/system/promises` module: `internal/system` with every function returning a promise instead of blocking. */
interface SystemAPIPromises {
    /** Starts a timer that will run for the specified number of seconds. */
    startTimer(time: number): Promise<number>;
    /** Cancels a timer previously started with startTimer. */
    cancelTimer(token: number): Promise<void>;
    /** Sets an alarm that will fire at the specified in-game time. */
    setAlarm(time: number): Promise<number>;
    /** Cancels an alarm previously started with setAlarm. */
    cancelAlarm(token: number): Promise<void>;
    /** Shuts down the computer immediately. */
    shutdown(): Promise<void>;
    /** Reboots the computer immediately. */
    reboot(): Promise<void>;
    /** Describes the environment the computer runs in: the mod and Minecraft version (e.g. */
    getHost(): Promise<string>;
    /** Returns the ID of the computer. */
    getComputerID(): Promise<number>;
    /** Returns the ID of the computer. */
    computerID(): Promise<number>;
    /** Returns the label of the computer, or null if none is set. */
    getComputerLabel(): Promise<string | null>;
    /** Returns the label of the computer, or null if none is set. */
    computerLabel(): Promise<string | null>;
    /** Set the label of this computer. */
    setComputerLabel(label?: string): Promise<void>;
    /** The JavaScript engine of this computer: the one it runs on, the one chosen for its next boots and the server's default. */
    getEngine(): Promise<EngineInfo>;
    /** Choose the JavaScript engine this computer boots with from its next boot on (reboot). */
    setEngine(engine?: 'graaljs' | 'default' | null): Promise<void>;
    /** Returns the number of seconds that the computer has been running. */
    clock(): Promise<number>;
    /** Returns the current time depending on the string passed in. */
    time(locale?: string): Promise<number>;
    /** Returns the day depending on the locale specified. */
    day(locale?: string): Promise<number>;
    /** Returns the number of milliseconds since an epoch depending on the locale. */
    epoch(locale?: string): Promise<number>;
    /** Pauses execution for the given number of game ticks (1 tick = 0.05 s). */
    sleep(ticks: number): Promise<void>;
    /** Yield the current task, letting other queued work run before resuming on the next tick. */
    yield(): Promise<void>;
}
declare function require(id: "internal/system/promises"): SystemAPIPromises;
declare module "internal/system/promises" { const systemPromises: SystemAPIPromises; export = systemPromises; }

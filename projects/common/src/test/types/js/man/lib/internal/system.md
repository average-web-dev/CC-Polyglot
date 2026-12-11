## Functions

Generated from the declarations of the native module `internal/system`.

- `startTimer(time: number): number`: Starts a timer that will run for the specified number of seconds.
- `cancelTimer(token: number): void`: Cancels a timer previously started with startTimer.
- `setAlarm(time: number): number`: Sets an alarm that will fire at the specified in-game time.
- `cancelAlarm(token: number): void`: Cancels an alarm previously started with setAlarm.
- `shutdown(): void`: Shuts down the computer immediately.
- `reboot(): void`: Reboots the computer immediately.
- `getHost(): string`: Describes the environment the computer runs in: the mod and Minecraft version (e.g.
- `getComputerID(): number`: Returns the ID of the computer.
- `computerID(): number`: Returns the ID of the computer.
- `getComputerLabel(): string | null`: Returns the label of the computer, or null if none is set.
- `computerLabel(): string | null`: Returns the label of the computer, or null if none is set.
- `setComputerLabel(label?: string): void`: Set the label of this computer.
- `getEngine(): EngineInfo`: The JavaScript engine of this computer: the one it runs on, the one chosen for its next boots and the server's default.
- `setEngine(engine?: 'graaljs' | 'default' | null): void`: Choose the JavaScript engine this computer boots with from its next boot on (reboot).
- `clock(): number`: Returns the number of seconds that the computer has been running.
- `time(locale?: string): number`: Returns the current time depending on the string passed in.
- `day(locale?: string): number`: Returns the day depending on the locale specified.
- `epoch(locale?: string): number`: Returns the number of milliseconds since an epoch depending on the locale.
- `sleep(ticks: number): void`: Pauses execution for the given number of game ticks (1 tick = 0.05 s).
- `yield(): void`: Yield the current task, letting other queued work run before resuming on the next tick.

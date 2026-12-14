/** The native events, fired by the computer: name → arguments. Scripts cannot emit these. */
interface EventMap {
    /** An alarm set with system.setAlarm fired. */
    alarm: [id: number];
    /** A command computer was sent arguments with /ccpolyglot queue: one event argument per word. */
    computer_command: [...args: string[]];
    /** A virtual console of the screen became visible (Alt+1 … Alt+9 or screen.show). */
    console_show: [console: number];
    /** A disk was inserted into a disk drive. */
    disk: [side: string];
    /** A disk was removed from a disk drive. */
    disk_eject: [side: string];
    /** Files were dropped onto the computer's terminal. */
    file_transfer: [files: TransferredFiles];
    /** The result of http.checkURL. */
    http_check: [url: string, success: boolean, reason?: string | null];
    /** An HTTP request failed; response is set when the server answered with an error status. */
    http_failure: [id: number, url: string, reason: string, response?: HttpResponseHandle | null];
    /** An HTTP request succeeded. */
    http_success: [id: number, url: string, response: HttpResponseHandle];
    /** A modem received a message on an open channel. */
    modem_message: [side: string, channel: number, replyChannel: number, message: unknown, distance?: number | null];
    /** A monitor changed size. */
    monitor_resize: [side: string];
    /** An advanced monitor was right-clicked. */
    monitor_touch: [side: string, x: number, y: number, pixelX: number, pixelY: number];
    /** A device was attached: on a side, or reached through a wired network. */
    peripheral: [id: string];
    /** A device was detached. */
    peripheral_detach: [id: string];
    /** Data read from a flowing TTY pipe (see setFlowing): the streams of the ROM's tty module turn it into their 'data' and 'end' events. */
    pipe_data: [pipe: number, data?: string | null, tty?: number | null];
    /** A full pipe drained below its capacity (or ended): its writers may go on. */
    pipe_drain: [pipe: number];
    /** A TTY pipe that a program is waiting on became readable (data, end of input or closed). */
    pipe_readable: [pipe: number];
    /** The player left-clicked: started to dig a block, attacked an entity, or swung into the air. */
    player_attack: [slot: number, item: string | null, sneaking: boolean, target?: PlayerTarget | null];
    /** The player started or stopped burning. */
    player_burning: [burning: boolean];
    /** The player took damage. */
    player_damage: [amount: number, source: string, attacker: string | null, health: number];
    /** An effect of the player was added, removed (also when it ran out) or changed (a stronger level, more time). */
    player_effect: [name: string, change: "added" | "removed" | "changed", amplifier: number, duration: number];
    /** Items in the player's inventory changed: moved, dropped, picked up, used up or changed in any other way. */
    player_inventory: [slots: number[]];
    /** The player right-clicked: a block, an entity, or the air with the item in their hand. */
    player_use: [hand: "main" | "off", slot: number, item: string | null, sneaking: boolean, target?: PlayerTarget | null];
    /** The player holding the pocket computer pressed one of the "Pocket Action" keys, and a process registered that action (pocket.registerAction). */
    pocket_action: [action: number, label: string];
    /** Fired when the redstone state on one of the computer's sides changes. */
    redstone: [side: string, strength: number];
    /** A speaker has room for more audio after playAudio filled its buffer. */
    speaker_audio_empty: [side: string];
    /** A main-thread task finished: result is the task's value on success, or the error message on failure. */
    task_complete: [id: number, success: boolean, result?: unknown];
    /** Ctrl+C was typed on a TTY in cooked mode (or the terminate button was pressed): the foreground program should stop. */
    terminate: [tty: number];
    /** A timer started with system.startTimer fired. */
    timer: [id: number];
    /** A TTY changed its size (a monitor that grew or changed its text scale, a virtual TTY given a new size). */
    tty_resize: [tty: number];
    /** Ctrl+Z was typed on a TTY in cooked mode: the foreground process group of the TTY should stop (SIGTSTP). */
    tty_suspend: [tty: number];
    /** Something was put into the turtle's burner, by a player in the turtle's screen or by a script (turtle.fillBurner). */
    turtle_burner: [];
    /** A flame in the turtle's burner went out: everything it gives has come in. */
    turtle_burnt: [fuel: string, energy: number, source: "burner" | "left" | "right"];
    /** The turtle's inventory changed. */
    turtle_inventory: [];
    /** A tool equipped on the turtle broke while digging or attacking and was removed. */
    turtle_tool_broken: [side: "left" | "right", item: string];
    /** A promise was rejected without a handler, and no running thread owns it (a program's own unhandled rejections fail that program instead). */
    unhandled_rejection: [error: Error];
    /** A websocket was closed: the server closed it, answered the close frame sent by close(), or did not answer it in time (code 1006); or the connection was lost (no code). */
    websocket_closed: [id: number, url: string, reason?: string | null, code?: number | null];
    /** A websocket could not connect. */
    websocket_failure: [id: number, url: string, reason: string];
    /** A websocket received a message: a text frame as a string (String), a binary frame as a Uint8Array (byte[]). */
    websocket_message: [id: number, url: string, message: string | Uint8Array, binary: boolean];
    /** A websocket connected. */
    websocket_success: [id: number, url: string, websocket: WebsocketHandle];
}

/**
 * Script-defined events sent with `events.emit`: name → arguments. Empty by default; declare your own events
 * by augmenting it (`declare global { interface CustomEventMap { my_event: [count: number]; } }` in a module),
 * which types `events.emit`, `on`, `once` and `off` for them.
 */
interface CustomEventMap {
}

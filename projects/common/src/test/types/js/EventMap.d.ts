/** The native events, fired by the computer: name → arguments. Scripts cannot emit these. */
interface EventMap {
    alarm: [id: number];
    computer_command: [...args: string[]];
    console_show: [console: number];
    disk: [side: string];
    disk_eject: [side: string];
    file_transfer: [files: TransferredFiles];
    http_check: [url: string, success: boolean, reason?: string | null];
    http_failure: [id: number, url: string, reason: string, response?: HttpResponseHandle | null];
    http_success: [id: number, url: string, response: HttpResponseHandle];
    modem_message: [side: string, channel: number, replyChannel: number, message: unknown, distance?: number | null];
    monitor_resize: [side: string];
    monitor_touch: [side: string, x: number, y: number, pixelX: number, pixelY: number];
    peripheral: [id: string];
    peripheral_detach: [id: string];
    pipe_data: [pipe: number, data?: string | null, tty?: number | null];
    pipe_drain: [pipe: number];
    pipe_readable: [pipe: number];
    redstone: [side: string, strength: number];
    speaker_audio_empty: [side: string];
    task_complete: [id: number, success: boolean, result?: unknown];
    terminate: [tty: number];
    timer: [id: number];
    tty_resize: [tty: number];
    tty_suspend: [tty: number];
    turtle_inventory: [];
    turtle_tool_broken: [side: "left" | "right", item: string];
    unhandled_rejection: [error: Error];
    websocket_closed: [id: number, url: string, reason?: string | null, code?: number | null];
    websocket_failure: [id: number, url: string, reason: string];
    websocket_message: [id: number, url: string, message: string | Uint8Array, binary: boolean];
    websocket_success: [id: number, url: string, websocket: WebsocketHandle];
}

/**
 * Script-defined events sent with `events.emit`: name → arguments. Empty by default; declare your own events
 * by augmenting it (`declare global { interface CustomEventMap { my_event: [count: number]; } }` in a module),
 * which types `events.emit`, `on`, `once` and `off` for them.
 */
interface CustomEventMap {
}

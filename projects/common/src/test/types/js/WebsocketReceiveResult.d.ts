/** The outcome of WebsocketHandle.receive: a message, or the reason none arrived (the socket was closed, or the wait timed out). */
type WebsocketReceiveResult =
    | { success: true; message: string; binary: false }
    | { success: true; message: Uint8Array; binary: true }
    | { success: false; reason: string };

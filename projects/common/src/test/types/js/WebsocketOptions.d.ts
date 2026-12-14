/** The options-object form of websocket's arguments. */
interface WebsocketOptions {
    /** The WebSocket URL to connect to. */
    url: string;
    /** Additional headers for the handshake request. */
    headers?: Record<string, string> | Map<string, string>;
    /** The connection timeout, in seconds. */
    timeout?: number;
    /**
     * Keep received messages for receive() / tryReceive() of the connected handle (the last 256), for programs that do
     * not listen to websocket_message events (Lua's websocket). The events are queued as well.
     */
    queue?: boolean;
}

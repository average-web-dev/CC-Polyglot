/** The options-object form of websocket's arguments. */
interface WebsocketOptions {
    /** The WebSocket URL to connect to. */
    url: string;
    /** Additional headers for the handshake request. */
    headers?: Record<string, string> | Map<string, string>;
    /** The connection timeout, in seconds. */
    timeout?: number;
}

/** The options-object form of websocket's arguments. */
interface WebsocketOptions {
    url: string;
    headers?: Record<string, string>;
    timeout?: number;
}

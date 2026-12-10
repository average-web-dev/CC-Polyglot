/** `WebsocketRequestHandle` as returned through a `/promises` module: every method returns a promise. */
interface WebsocketRequestHandlePromises {
    readonly id: number;
    /** Cancel the connection attempt or, once connected, drop the connection at once, without a closing handshake (unlike close() of the websocket_success handle). */
    close(): Promise<void>;
}

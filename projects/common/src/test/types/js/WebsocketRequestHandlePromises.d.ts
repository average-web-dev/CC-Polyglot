/** `WebsocketRequestHandle` as returned through a `/promises` module: every method returns a promise. */
interface WebsocketRequestHandlePromises {
    readonly id: number;
    /** Cancel the connection attempt or, once connected, drop the connection at once, without a closing handshake (unlike close() of the websocket_success handle). */
    close(): Promise<void>;
    /** Wait until the connection is open or has failed, blocking the calling process: for languages whose programs wait without events (Lua's websocket.connect). */
    await(): Promise<WebsocketConnectOutcome>;
}

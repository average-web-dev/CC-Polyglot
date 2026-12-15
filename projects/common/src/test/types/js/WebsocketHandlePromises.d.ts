/** `WebsocketHandle` as returned through a `/promises` module: every method returns a promise. */
interface WebsocketHandlePromises {
    readonly id: number;
    /** Wait for a message from the server. */
    receive(timeout?: number): Promise<WebsocketReceiveResult>;
    /** Send a websocket message to the connected server. */
    send(message: string | ArrayBufferView | ArrayBuffer, binary?: boolean): Promise<void>;
    /** Close this websocket: send a close frame to the server and wait for its answer. */
    close(code?: number, reason?: string): Promise<void>;
    /** Get an object containing the headers from the handshake response, in a format similar to that required by HTTPAPI.request. */
    getResponseHeaders(): Promise<[string, string][]>;
    /** The oldest received message kept for this connection, without waiting: for connections opened with the queue option (Lua's websocket/async waits for the events and then takes the message here). */
    tryReceive(): Promise<WebsocketReceiveResult | null>;
    /** How the connection ended: what its websocket_closed event says. */
    getCloseStatus(): Promise<WebsocketCloseStatus | null>;
}

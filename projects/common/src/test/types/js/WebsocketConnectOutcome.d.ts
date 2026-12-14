/** How a connection attempt ended, as await gives it. */
interface WebsocketConnectOutcome {
    /** The open connection. */
    websocket: WebsocketHandle | null;
    /** Why the connection failed, absent for an open one. */
    error: string | null;
}

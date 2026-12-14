/** How the connection ended. */
interface WebsocketCloseStatus {
    /** The close code, absent if the connection was lost without one. */
    code: number | null;
    /** The close reason, or why the connection was lost. */
    reason: string | null;
}

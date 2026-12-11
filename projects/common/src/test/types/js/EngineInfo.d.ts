/** The JavaScript engines of a computer (getEngine). */
interface EngineInfo {
    /** The engine the computer runs on now. */
    running: 'graaljs';
    /** The engine chosen for its next boots, or null for the server's default. */
    selected: 'graaljs' | null;
    /** The server's default engine. */
    serverDefault: 'graaljs';
}

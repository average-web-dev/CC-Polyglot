/** The `internal/screen/promises` module: `internal/screen` with every function returning a promise instead of blocking. */
interface ScreenAPIPromises {
    /** Take over the screen: from now on it shows the visible console, and keyboard and mouse input go to it. */
    activate(): Promise<void>;
    /** Whether the screen shows the consoles yet. */
    isActive(): Promise<boolean>;
    /** The TTYs of the virtual consoles, in order. */
    getConsoles(): Promise<TtyHandlePromises[]>;
    /** The TTY of a virtual console. */
    getConsole(index: number): Promise<TtyHandlePromises>;
    /** The number of virtual consoles. */
    getConsoleCount(): Promise<number>;
    /** The console that is shown. */
    getVisible(): Promise<number>;
    /** Show another console. */
    show(index: number): Promise<void>;
    /** Whether the screen can show colours (an advanced computer). */
    isColor(): Promise<boolean>;
}
declare function require(id: "internal/screen/promises"): ScreenAPIPromises;
declare module "internal/screen/promises" { const screenPromises: ScreenAPIPromises; export = screenPromises; }

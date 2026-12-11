interface ScreenAPI {
    /** Take over the screen: from now on it shows the visible console, and keyboard and mouse input go to it. */
    activate(): void;
    /** Whether the screen shows the consoles yet. */
    isActive(): boolean;
    /** The TTYs of the virtual consoles, in order. */
    getConsoles(): TtyHandle[];
    /** The TTY of a virtual console. */
    getConsole(index: number): TtyHandle;
    /** The number of virtual consoles. */
    getConsoleCount(): number;
    /** The console that is shown. */
    getVisible(): number;
    /** Show another console. */
    show(index: number): void;
    /** Whether the screen can show colours (an advanced computer). */
    isColor(): boolean;
}
/** Meant for ROM library code (`/rom/lib`); programs use the public module around it. */
declare function require(id: "internal/screen"): ScreenAPI;
declare module "internal/screen" { const screen: ScreenAPI; export = screen; }

## Functions

Generated from the declarations of the native module `internal/screen`.

- `activate(): void`: Take over the screen: from now on it shows the visible console, and keyboard and mouse input go to it.
- `isActive(): boolean`: Whether the screen shows the consoles yet.
- `getConsoles(): TtyHandle[]`: The TTYs of the virtual consoles, in order.
- `getConsole(index: number): TtyHandle`: The TTY of a virtual console.
- `getConsoleCount(): number`: The number of virtual consoles.
- `getVisible(): number`: The console that is shown.
- `show(index: number): void`: Show another console.
- `isColor(): boolean`: Whether the screen can show colours (an advanced computer).

CraftOS is the operating system of CC: Tweaked, with its own Lua shell and programs (`ls`, `edit`, `lua`, …) and
APIs (`fs`, `term`, `os`, `textutils`, `rednet`, …). `craftos` runs it as a process of this computer, so a CC
program runs unchanged next to the programs of this system.

Inside CraftOS, paths are CC's: `rom/` is CraftOS's own ROM (`/rom/craftos/rom` here), everything else is this
computer's file system. CraftOS can do what the process that runs it may do, nothing more. `exit`, `shutdown` and
`reboot` end the process.

To start the computer in CraftOS, as a CC computer does, choose it for the first console:

    config set console.shell craftos

From the next boot on, the first console runs CraftOS instead of bash. There `reboot` reboots the computer (back into
CraftOS), and `exit` or `shutdown` returns to bash until the next boot. `config set console.shell bash` (or `config
unset console.shell`) switches back. The other consoles always run bash.

Keys: Ctrl+T (or Ctrl+C) sends `terminate`. The terminal is a simple one for now: CraftOS writes through the TTY,
so windows, the palette and the full keyboard arrive in a later version.

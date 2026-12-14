## Functions

Generated from the declarations of the native module `internal/peripheral`.

- `getNames(): string[]`: The ids of every attached device, on a side, on none (part of the computer) or reached through a network, sorted.
- `getDeviceOn(sideName: string): string | null`: The id of the device on a side.
- `getUuid(name: string): string | null`: The UUID of a device: kept with the device next to its id, like a Linux file system's UUID.
- `nameDevice(id: string, name: string): boolean`: Name an attached device in /dev: its file /dev/<name> and /dev/by-uuid/<uuid>, both { id, uuid, types } as JSON.
- `unnameDevice(id: string): string | null`: Remove a device's files from /dev (it was detached).
- `resolve(idOrPath: string): string | null`: The id of the attached device something names: its id, a side, its UUID, or its path in /dev (/dev/monitor0, /dev/by-uuid/<uuid>).
- `getPath(id: string): string | null`: A device's path in /dev, once the OS named it.
- `isPresent(name: string): boolean`: Whether a device is attached.
- `getType(name: string): string[] | null`: The types of a device: its primary type first, then any additional types.
- `hasType(name: string, type: string): boolean | null`: Whether a device has a type (primary or additional).
- `getMethods(name: string): string[] | null`: The names of the methods a device provides.
- `call(name: string, method: string, ...args: unknown[]): unknown`: Call a method of a device.

## Functions

Generated from the declarations of the native module `internal/peripheral`.

- `getNames(): string[]`: The ids of every attached device, on a side or reached through a network, sorted.
- `getDeviceOn(sideName: string): string | null`: The id of the device on a side.
- `getUuid(name: string): string | null`: The UUID of a device: kept with the device next to its id, like a Linux file system's UUID.
- `setDeviceFile(name: string, contents: string): void`: Create or replace a device file in /dev.
- `removeDeviceFile(name: string): boolean`: Remove a device file from /dev.
- `isPresent(name: string): boolean`: Whether a device is attached.
- `getType(name: string): string[] | null`: The types of a device: its primary type first, then any additional types.
- `hasType(name: string, type: string): boolean | null`: Whether a device has a type (primary or additional).
- `getMethods(name: string): string[] | null`: The names of the methods a device provides.
- `call(name: string, method: string, ...args: unknown[]): unknown`: Call a method of a device.

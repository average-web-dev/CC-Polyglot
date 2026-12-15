interface PeripheralAPI {
    /** The ids of every attached device, on a side, on none (part of the computer) or reached through a network, sorted. */
    getNames(): string[];
    /** The id of the device on a side. */
    getDeviceOn(sideName: string): string | null;
    /** The UUID of a device: kept with the device next to its id, like a Linux file system's UUID. */
    getUuid(name: string): string | null;
    /** Name an attached device in /dev: its file /dev/<name> and /dev/by-uuid/<uuid>, both { id, uuid, types } as JSON. */
    nameDevice(id: string, name: string): boolean;
    /** Remove a device's files from /dev (it was detached). */
    unnameDevice(id: string): string | null;
    /** The id of the attached device something names: its id, a side, its UUID, or its path in /dev (/dev/monitor0, /dev/by-uuid/<uuid>). */
    resolve(idOrPath: string): string | null;
    /** A device's path in /dev, once the OS named it. */
    getPath(id: string): string | null;
    /** Whether a device is attached. */
    isPresent(name: string): boolean;
    /** The types of a device: its primary type first, then any additional types. */
    getType(name: string): string[] | null;
    /** Whether a device has a type (primary or additional). */
    hasType(name: string, type: string): boolean | null;
    /** The names of the methods a device provides. */
    getMethods(name: string): string[] | null;
    /** Call a method of a device. */
    call(name: string, method: string, ...args: unknown[]): unknown;
}
/** Meant for ROM library code (`/rom/lib`); programs use the public module around it. */
declare function require(id: "internal/peripheral"): PeripheralAPI;
declare module "internal/peripheral" { const peripheral: PeripheralAPI; export = peripheral; }

/** The `internal/peripheral/promises` module: `internal/peripheral` with every function returning a promise instead of blocking. */
interface PeripheralAPIPromises {
    /** The ids of every attached device, on a side, on none (part of the computer) or reached through a network, sorted. */
    getNames(): Promise<string[]>;
    /** The id of the device on a side. */
    getDeviceOn(sideName: string): Promise<string | null>;
    /** The UUID of a device: kept with the device next to its id, like a Linux file system's UUID. */
    getUuid(name: string): Promise<string | null>;
    /** Name an attached device in /dev: its file /dev/<name> and /dev/by-uuid/<uuid>, both { id, uuid, types } as JSON. */
    nameDevice(id: string, name: string): Promise<boolean>;
    /** Remove a device's files from /dev (it was detached). */
    unnameDevice(id: string): Promise<string | null>;
    /** The id of the attached device something names: its id, a side, its UUID, or its path in /dev (/dev/monitor0, /dev/by-uuid/<uuid>). */
    resolve(idOrPath: string): Promise<string | null>;
    /** A device's path in /dev, once the OS named it. */
    getPath(id: string): Promise<string | null>;
    /** Whether a device is attached. */
    isPresent(name: string): Promise<boolean>;
    /** The types of a device: its primary type first, then any additional types. */
    getType(name: string): Promise<string[] | null>;
    /** Whether a device has a type (primary or additional). */
    hasType(name: string, type: string): Promise<boolean | null>;
    /** The names of the methods a device provides. */
    getMethods(name: string): Promise<string[] | null>;
    /** Call a method of a device. */
    call(name: string, method: string, ...args: unknown[]): Promise<unknown>;
}
declare function require(id: "internal/peripheral/promises"): PeripheralAPIPromises;
declare module "internal/peripheral/promises" { const peripheralPromises: PeripheralAPIPromises; export = peripheralPromises; }

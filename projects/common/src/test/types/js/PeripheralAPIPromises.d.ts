/** The `internal/peripheral/promises` module: `internal/peripheral` with every function returning a promise instead of blocking. */
interface PeripheralAPIPromises {
    /** The ids of every attached device, on a side or reached through a network, sorted. */
    getNames(): Promise<string[]>;
    /** The id of the device on a side. */
    getDeviceOn(sideName: string): Promise<string | null>;
    /** The UUID of a device: kept with the device next to its id, like a Linux file system's UUID. */
    getUuid(name: string): Promise<string | null>;
    /** Create or replace a device file in /dev. */
    setDeviceFile(name: string, contents: string): Promise<void>;
    /** Remove a device file from /dev. */
    removeDeviceFile(name: string): Promise<boolean>;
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

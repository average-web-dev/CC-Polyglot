/** The `internal/commands/promises` module: `internal/commands` with every function returning a promise instead of blocking. */
interface CommandAPIPromises {
    /** Execute a specific command. */
    exec(command: string): Promise<CommandResult>;
    /** Asynchronously execute a command. */
    execAsync(command: string): Promise<number>;
    /** List all available commands which the computer has permission to execute. */
    list(...path: string[]): Promise<string[]>;
    /** Get the name of the dimension the current command computer is in, such as minecraft:overworld. */
    getDimension(): Promise<string>;
    /** Get the position of the current command computer. */
    getBlockPosition(): Promise<BlockPosition>;
    /** Get information about a range of blocks. */
    getBlockInfos(minX: number, minY: number, minZ: number, maxX: number, maxY: number, maxZ: number, dimension?: string): Promise<BlockInfo[]>;
    /** Get some basic information about a block. */
    getBlockInfo(x: number, y: number, z: number, dimension?: string): Promise<BlockInfo>;
    /** Get all entities matching the given selector. */
    getEntities(selector: string): Promise<EntityDetail[]>;
}
declare function require(id: "internal/commands/promises"): CommandAPIPromises;
declare module "internal/commands/promises" { const commandsPromises: CommandAPIPromises; export = commandsPromises; }

interface CommandAPI {
    /** Execute a specific command. */
    exec(command: string): CommandResult;
    /** Asynchronously execute a command. */
    execAsync(command: string): number;
    /** List all available commands which the computer has permission to execute. */
    list(...path: string[]): string[];
    /** Get the name of the dimension the current command computer is in, such as minecraft:overworld. */
    getDimension(): string;
    /** Get the position of the current command computer. */
    getBlockPosition(): BlockPosition;
    /** Get information about a range of blocks. */
    getBlockInfos(minX: number, minY: number, minZ: number, maxX: number, maxY: number, maxZ: number, dimension?: string): BlockInfo[];
    /** Get some basic information about a block. */
    getBlockInfo(x: number, y: number, z: number, dimension?: string): BlockInfo;
    /** Get all entities matching the given selector. */
    getEntities(selector: string): EntityDetail[];
}
/** Meant for ROM library code (`/rom/lib`); programs use the public module around it. */
declare function require(id: "internal/commands"): CommandAPI;
declare module "internal/commands" { const commands: CommandAPI; export = commands; }

## Functions

Generated from the declarations of the native module `internal/commands`.

- `exec(command: string): CommandResult`: Execute a specific command.
- `execAsync(command: string): number`: Asynchronously execute a command.
- `list(...path: string[]): string[]`: List all available commands which the computer has permission to execute.
- `getDimension(): string`: Get the name of the dimension the current command computer is in, such as minecraft:overworld.
- `getBlockPosition(): BlockPosition`: Get the position of the current command computer.
- `getBlockInfos(minX: number, minY: number, minZ: number, maxX: number, maxY: number, maxZ: number, dimension?: string): BlockInfo[]`: Get information about a range of blocks.
- `getBlockInfo(x: number, y: number, z: number, dimension?: string): BlockInfo`: Get some basic information about a block.
- `getEntities(selector: string): EntityDetail[]`: Get all entities matching the given selector.

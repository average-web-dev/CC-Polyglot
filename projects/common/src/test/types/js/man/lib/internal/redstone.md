## Functions

Generated from the declarations of the native module `internal/redstone`.

- `getSides(): ComputerSide[]`: Returns a table containing the six sides of the computer.
- `setOutput(side: ComputerSide, on: boolean): void`: Turn the redstone signal of a specific side on or off.
- `getOutput(side: ComputerSide): boolean`: Get the current redstone output of a specific side.
- `getInput(side: ComputerSide): boolean`: Get the current redstone input of a specific side.
- `setAnalogOutput(side: ComputerSide, value: number): void`: Set the redstone signal strength for a specific side.
- `setAnalogueOutput(side: ComputerSide, value: number): void`: Set the redstone signal strength for a specific side.
- `getAnalogOutput(side: ComputerSide): number`: Get the redstone output signal strength for a specific side.
- `getAnalogueOutput(side: ComputerSide): number`: Get the redstone output signal strength for a specific side.
- `getAnalogInput(side: ComputerSide): number`: Get the redstone input signal strength for a specific side.
- `getAnalogueInput(side: ComputerSide): number`: Get the redstone input signal strength for a specific side.
- `setBundledOutput(side: ComputerSide, states: Partial<Record<Dye, boolean>>): void`: Turn channels of the bundled cable output on a specific side on or off: the channels named in states change, the others stay as they are.
- `setAllBundledOutput(side: ComputerSide, on: boolean): void`: Turn all 16 channels of the bundled cable output on a specific side on or off.
- `getBundledOutput(side: ComputerSide): Record<Dye, boolean>`: Get the bundled cable output for a specific side.
- `getBundledInput(side: ComputerSide): Record<Dye, boolean>`: Get the bundled cable input for a specific side.

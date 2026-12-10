/** The `internal/redstone/promises` module: `internal/redstone` with every function returning a promise instead of blocking. */
interface RedstoneAPIPromises {
    /** Returns a table containing the six sides of the computer. */
    getSides(): Promise<ComputerSide[]>;
    /** Turn the redstone signal of a specific side on or off. */
    setOutput(side: ComputerSide, on: boolean): Promise<void>;
    /** Get the current redstone output of a specific side. */
    getOutput(side: ComputerSide): Promise<boolean>;
    /** Get the current redstone input of a specific side. */
    getInput(side: ComputerSide): Promise<boolean>;
    /** Set the redstone signal strength for a specific side. */
    setAnalogOutput(side: ComputerSide, value: number): Promise<void>;
    /** Set the redstone signal strength for a specific side. */
    setAnalogueOutput(side: ComputerSide, value: number): Promise<void>;
    /** Get the redstone output signal strength for a specific side. */
    getAnalogOutput(side: ComputerSide): Promise<number>;
    /** Get the redstone output signal strength for a specific side. */
    getAnalogueOutput(side: ComputerSide): Promise<number>;
    /** Get the redstone input signal strength for a specific side. */
    getAnalogInput(side: ComputerSide): Promise<number>;
    /** Get the redstone input signal strength for a specific side. */
    getAnalogueInput(side: ComputerSide): Promise<number>;
    /** Turn channels of the bundled cable output on a specific side on or off: the channels named in states change, the others stay as they are. */
    setBundledOutput(side: ComputerSide, states: Partial<Record<Dye, boolean>>): Promise<void>;
    /** Turn all 16 channels of the bundled cable output on a specific side on or off. */
    setAllBundledOutput(side: ComputerSide, on: boolean): Promise<void>;
    /** Get the bundled cable output for a specific side. */
    getBundledOutput(side: ComputerSide): Promise<Record<Dye, boolean>>;
    /** Get the bundled cable input for a specific side. */
    getBundledInput(side: ComputerSide): Promise<Record<Dye, boolean>>;
}
declare function require(id: "internal/redstone/promises"): RedstoneAPIPromises;
declare module "internal/redstone/promises" { const redstonePromises: RedstoneAPIPromises; export = redstonePromises; }

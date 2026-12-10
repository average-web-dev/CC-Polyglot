// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `turtle` — a turtle's movement, tools, inventory and energy (ROM module /rom/lang/js/lib/turtle around the native
// `internal/turtle`; only on turtles).

interface TurtleModule extends TurtleAPI {
    /**
     * Pull energy from the block on `side` until `amount` FE arrived or nothing moves any more (source dry, turtle
     * full, rate 0), so it never hangs. Returns the energy absorbed.
     */
    absorbUntil(side: ComputerSide, amount: number): number;
    /** Push energy into the block on `side` until `amount` FE arrived or nothing moves any more. Returns the energy moved. */
    transferUntil(side: ComputerSide, amount: number): number;
    /** Fill the turtle's energy store from the block on `side`; returns the energy absorbed. */
    chargeToFull(side: ComputerSide): number;
    /** Empty the turtle's energy store into the block on `side`; returns the energy transferred. */
    drainEmpty(side: ComputerSide): number;
}
interface TurtleModulePromises extends TurtleAPIPromises {
    absorbUntil(side: ComputerSide, amount: number): Promise<number>;
    transferUntil(side: ComputerSide, amount: number): Promise<number>;
    chargeToFull(side: ComputerSide): Promise<number>;
    drainEmpty(side: ComputerSide): Promise<number>;
}

declare function require(id: "turtle"): TurtleModule;
declare function require(id: "turtle/promises"): TurtleModulePromises;
declare module "turtle" { const turtle: TurtleModule; export = turtle; }
declare module "turtle/promises" { const turtlePromises: TurtleModulePromises; export = turtlePromises; }

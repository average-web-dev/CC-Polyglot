/** What the turtle's burner holds and does. */
interface BurnerState {
    /** The item in the burner's slot (its basic details), null if it is empty. */
    item: ItemDetail | null;
    /** Whether a flame burns. It pauses while the turtle is full. */
    burning: boolean;
    /** What burns: an item's or a fluid's id; null if no flame burns. */
    fuel: string | null;
    /** The ticks until the flame goes out, at the burn rate (more while the turtle is full). */
    ticksLeft: number;
    /** The energy (FE) still to come from the flame. getEnergy does not count it. */
    energyLeft: number;
    /** The burn rate, in FE per tick. */
    rate: number;
    /** What the burner does with an item that holds energy (see setBurnerMode). */
    mode: "charge" | "discharge" | "off";
    /**
     * Where the flame's fuel comes from: "burner" (its slot) or the side of an equipped tank; null if no flame burns.
     */
    source: "burner" | "left" | "right" | null;
    /** Whether an equipped tank feeds the flame. */
    feeding: boolean;
}

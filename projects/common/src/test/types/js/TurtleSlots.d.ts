/** What some of the turtle's slots hold. */
interface TurtleSlots {
    /** How many slots there are. */
    size: number;
    /** What is in them, by slot (from 0; only the slots that hold something). */
    items: Map<number, ItemBasicDetail>;
}

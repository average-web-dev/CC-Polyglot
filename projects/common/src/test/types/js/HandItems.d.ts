/** What a turtle's hands hold. */
interface HandItems {
    /** The item in the left hand, null if it is empty. */
    left: ItemDetail | null;
    /** The item in the right hand (the main hand), null if it is empty. */
    right: ItemDetail | null;
}

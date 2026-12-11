/** An effect of a potion. */
interface ItemPotionEffect {
    /** The effect's id. */
    name: string;
    /** Its name as the tooltip shows it. */
    displayName: string;
    /** Its potency (II, III, …) if above I. */
    potency: number | null;
    /** Its duration in seconds (Infinity for an endless effect), missing for an instant one. */
    duration: number | null;
}

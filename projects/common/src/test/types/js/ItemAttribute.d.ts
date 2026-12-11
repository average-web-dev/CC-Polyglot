/** An attribute modifier of an item (+7 Attack Damage in its tooltip). */
interface ItemAttribute {
    /** The attribute's id. */
    attribute: string;
    /** The attribute's name. */
    displayName: string;
    /** The modifier's id. */
    id: string;
    /** The amount the modifier adds or multiplies. */
    amount: number;
    /** How the amount applies (add_value, add_multiplied_base, …). */
    operation: string;
    /** Where the item must be for the modifier to apply (mainhand, any, …). */
    slot: string;
}

/** Full information about an item (getItemDetail, turtle.getItemDetail(slot, true), turtle.getEquippedLeft(), …). */
interface ItemDetail {
    /** The item id, e.g. "minecraft:dirt". */
    name: string;
    /** The number of items. */
    count: number;
    /** A hash of the item's non-default components. */
    nbt?: string;
    /** The item's name as a player sees it. */
    displayName: string;
    /** How many of the item fit in one stack. */
    maxCount: number;
    /** The damage taken, if the item can be damaged. */
    damage?: number;
    /** The damage the item takes before it breaks, if it can be damaged. */
    maxDamage?: number;
    /** The remaining durability between 0 and 1, when the item shows a durability bar. */
    durability?: number;
    /** The energy the item holds, if it holds energy (FE). */
    energy?: ItemEnergy;
    /**
     * What the item holds (items, fluids, energy), if anything: equipped, it is the inventory, fluid_storage or
     * energy_storage device.
     */
    holds?: ItemHolds;
    /** The block the item places, if it places one. */
    block?: ItemBlock;
    /** Every tag id the item has. */
    tags: Set<string>;
    /** The creative tabs the item appears on. */
    itemGroups: ItemGroup[];
    /** The lines of the item's lore. */
    lore?: string[];
    /** The item's enchantments (stored ones of a book too), as its tooltip shows them. */
    enchantments?: ItemEnchantment[];
    /** The effects of a potion, tipped arrow and similar. */
    potionEffects?: ItemPotionEffect[];
    /** Whether the item is unbreakable (when its tooltip shows it). */
    unbreakable?: boolean;
    /** The item's attribute modifiers, hidden ones too. */
    attributes?: ItemAttribute[];
    /** How many components the item has, its defaults included. */
    componentCount: number;
    /** The map colour of the item's block, if it places one. */
    mapColor?: number;
    /** The same as mapColor. */
    mapColour?: number;
    /**
     * The components that make the item differ from a plain one of its kind, by id, as they are saved; only in the
     * detailed form and while the server shows them (item_components).
     */
    components?: Record<string, unknown>;
    /** Components that could not be shown: too large, or no plain value. */
    componentsOmitted?: string[];
    /** Default components of the item that this stack removed. */
    componentsRemoved?: string[];
    /** The item's tooltip as with advanced tooltips (F3 + H), one string per line; only in the detailed form. */
    tooltip?: string[];
    /** Fields added by other mods' detail providers. */
    [field: string]: unknown;
}

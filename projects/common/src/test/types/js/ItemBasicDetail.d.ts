/** The basic information about an item, as inventory list() returns it. */
interface ItemBasicDetail {
    /** The item id, e.g. "minecraft:dirt". */
    name: string;
    /** The number of items. */
    count: number;
    /** A hash of the item's non-default components, so otherwise identical stacks can be told apart. */
    nbt?: string;
    /** Fields added by other mods' detail providers. */
    [field: string]: unknown;
}

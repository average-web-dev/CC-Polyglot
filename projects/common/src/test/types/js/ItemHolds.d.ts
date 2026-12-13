/** What an item holds: a shulker box or another mod's backpack items, a bucket or a tank fluids, a battery energy. */
interface ItemHolds {
    /** Whether it holds items. */
    items: boolean;
    /** Whether it holds fluids. */
    fluids: boolean;
    /** Whether it holds energy. */
    energy: boolean;
}

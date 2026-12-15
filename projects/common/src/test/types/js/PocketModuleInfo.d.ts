/** A module of the pocket computer. */
interface PocketModuleInfo {
    /** The module slot. Counts from 0. */
    slot: number;
    /** The module's device name; null for a module without a device. */
    name: string | null;
    /** The module's item (its details). */
    item: ItemDetail;
}

/** Information about an entity (commands.getEntities()). */
interface EntityDetail {
    /** The entity type's id, e.g. "minecraft:cow". */
    name: string;
    /** The entity's name; only in the full details. */
    displayName?: string;
    /** Every tag id of the entity's type; only in the full details. */
    tags?: Set<string>;
    /** The health of a living entity. */
    health?: number;
    /** The maximum health of a living entity. */
    maxHealth?: number;
    /** Fields added by other mods' detail providers. */
    [field: string]: unknown;
}

/** What a pocket computer's player looks at. */
interface PocketTargetDetail {
    /** "block" or "entity". */
    kind: "block" | "entity";
    /** How far the point looked at is from the player's eyes, in blocks. */
    distance: number;
    /** The side of the block looked at ("north", "up", …); only for a block. */
    face: string | null;
    /** The block's details; only for a block. */
    block: BlockDetail | null;
    /** The entity's details; only for an entity. */
    entity: EntityDetail | null;
}

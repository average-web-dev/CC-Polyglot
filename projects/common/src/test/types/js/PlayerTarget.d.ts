/** What the player looks at. */
interface PlayerTarget {
    /** "block" or "entity". */
    kind: "block" | "entity";
    /** How far the point looked at is from the player's eyes, in blocks. */
    distance: number;
    /** From the player's eyes to the point looked at, in blocks: its length is distance. */
    vector: LookVector;
    /** The side of the block looked at ("north", "up", …); only for a block. */
    face: string | null;
    /** The block's details; only for a block. */
    block: BlockDetail | null;
    /** The entity's details; only for an entity. */
    entity: EntityDetail | null;
}

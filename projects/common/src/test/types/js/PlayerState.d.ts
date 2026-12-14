/** A player's state. */
interface PlayerState {
    /** The health, in half hearts. */
    health: number;
    /** The most health. */
    maxHealth: number;
    /** The extra health from absorption. */
    absorption: number;
    /** The armour points. */
    armor: number;
    /** The food level, 0 to 20. */
    food: number;
    /** The saturation. */
    saturation: number;
    /** The air left under water, in ticks. */
    air: number;
    /** The most air. */
    maxAir: number;
    /** Whether the player burns. */
    onFire: boolean;
    /** How many more ticks they burn, 0 if they do not. */
    fireTicks: number;
    /** Whether they are fully frozen (powder snow). */
    frozen: boolean;
    /** The active effects. */
    effects: PlayerEffect[];
    /** The experience level. */
    experienceLevel: number;
}

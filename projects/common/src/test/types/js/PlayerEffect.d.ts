/** An effect on a player. */
interface PlayerEffect {
    /** The effect's id ("minecraft:fire_resistance"). */
    name: string;
    /** The amplifier: 0 for level I. */
    amplifier: number;
    /** The ticks left, -1 for an infinite effect. */
    duration: number;
    /** Whether it comes from a beacon or a conduit. */
    ambient: boolean;
}

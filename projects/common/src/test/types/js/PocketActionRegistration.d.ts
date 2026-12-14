/** A registration. */
interface PocketActionRegistration {
    /** The action, from 1 to 4. */
    action: number;
    /** What the action does, for the player. */
    label: string;
    /** Whether it gives way to a normal registration. */
    fallback: boolean;
    /** The process holding it. */
    pid: number;
    /** Whether a key press goes to it now (a fallback is not while a normal registration is there). */
    active: boolean;
}

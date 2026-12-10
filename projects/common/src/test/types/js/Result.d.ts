/** The outcome of a "can-fail" script action: a success, or a failure carrying a human-readable reason. */
type Result =
    | { success: true }
    | { success: false; reason: string };

/** The outcome of a turtle inspect command. */
type InspectResult =
    | { success: true; data: BlockDetail }
    | { success: false; reason: string };

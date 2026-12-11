/** What a command printed, when it succeeded. */
interface CommandOutput {
    /** The command's messages, one line each, every line ending with a newline. */
    stdout: string;
    /** The command's error messages, in the same form. */
    stderr: string;
    /** The number of "affected" objects (the definition varies from command to command). */
    affected: number;
}

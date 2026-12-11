/** What a command printed, when it succeeded. */
interface CommandOutput {
    stdout: string;
    stderr: string;
    affected: number;
}

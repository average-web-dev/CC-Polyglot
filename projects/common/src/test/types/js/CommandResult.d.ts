/** The result of running a command with exec (or, as the task_complete result, execAsync). */
interface CommandResult {
    success: boolean;
    output: string[];
    affected: number | null;
}

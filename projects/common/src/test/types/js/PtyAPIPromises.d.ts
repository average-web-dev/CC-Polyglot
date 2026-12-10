/** The `internal/pty/promises` module: `internal/pty` with every function returning a promise instead of blocking. */
interface PtyAPIPromises {
    /** Create a virtual TTY: not attached to a device, its output is read from stdout/stderr and its input written to stdin. */
    create(columns?: number, rows?: number): Promise<TtyHandlePromises>;
    /** Create a pipe, as for a pipeline or a child's stdio: what is written to it is read at the other end, and end() closes it (readers get end of input once the buffered data is read). */
    createPipe(capacity?: number): Promise<PipeHandlePromises>;
}
declare function require(id: "internal/pty/promises"): PtyAPIPromises;
declare module "internal/pty/promises" { const ptyPromises: PtyAPIPromises; export = ptyPromises; }

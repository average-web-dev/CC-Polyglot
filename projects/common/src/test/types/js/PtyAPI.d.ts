interface PtyAPI {
    /** Create a virtual TTY: not attached to a device, its output is read from stdout/stderr and its input written to stdin. */
    create(columns?: number, rows?: number): TtyHandle;
    /** Create a pipe, as for a pipeline or a child's stdio: what is written to it is read at the other end, and end() closes it (readers get end of input once the buffered data is read). */
    createPipe(capacity?: number): PipeHandle;
}
/** Meant for ROM library code (`/rom/lib`); programs use the public module around it. */
declare function require(id: "internal/pty"): PtyAPI;
declare module "internal/pty" { const pty: PtyAPI; export = pty; }

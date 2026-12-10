/** `ReadHandle` as returned through a `/promises` module: every method returns a promise. */
interface ReadHandlePromises {
    /** Read a number of bytes from this file. */
    read(): Promise<string | number | null>;
    read(count: number): Promise<string | Uint8Array | null>;
    /** Read the remainder of the file. */
    readAll(): Promise<string | Uint8Array | null>;
    /** Read a line from the file. */
    readLine(withTrailing?: boolean): Promise<string | Uint8Array | null>;
    /** Seek to a new position within the file, changing where bytes are written to. */
    seek(whence?: string, offset?: number): Promise<number>;
    /** Close this file, freeing any resources it uses. */
    close(): Promise<void>;
}

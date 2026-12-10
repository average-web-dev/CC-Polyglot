interface ReadHandle {
    /** Read a number of bytes from this file. */
    read(): string | number | null;
    read(count: number): string | Uint8Array | null;
    /** Read the remainder of the file. */
    readAll(): string | Uint8Array | null;
    /** Read a line from the file. */
    readLine(withTrailing?: boolean): string | Uint8Array | null;
    /** Seek to a new position within the file, changing where bytes are written to. */
    seek(whence?: string, offset?: number): number;
    /** Close this file, freeing any resources it uses. */
    close(): void;
}

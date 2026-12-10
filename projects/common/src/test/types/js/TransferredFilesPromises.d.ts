/** `TransferredFiles` as returned through a `/promises` module: every method returns a promise. */
interface TransferredFilesPromises {
    /** All the files that are being transferred to this computer. */
    getFiles(): Promise<TransferredFilePromises[]>;
}

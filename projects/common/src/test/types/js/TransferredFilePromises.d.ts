/** `TransferredFile` as returned through a `/promises` module: every method returns a promise. */
interface TransferredFilePromises extends ReadHandlePromises {
    /** Get the name of this file being transferred. */
    getName(): Promise<string>;
}

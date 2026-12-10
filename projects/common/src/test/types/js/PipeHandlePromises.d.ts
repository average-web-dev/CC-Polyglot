/** `PipeHandle` as returned through a `/promises` module: every method returns a promise. */
interface PipeHandlePromises {
    /** The id of this pipe, as carried by the pipe_data and pipe_readable events. */
    getId(): Promise<number>;
    /** Wait until data is available and return it: everything buffered up to the next end of input. */
    read(): Promise<string | undefined>;
    /** Return what can be read now, without waiting. */
    tryRead(): Promise<string | undefined>;
    /** Write text. */
    write(data: string): Promise<boolean>;
    /** Write bytes, taken as Latin-1, one character each (the terminal's character set); as write otherwise. */
    write(data: string | ArrayBufferView | ArrayBuffer): Promise<boolean>;
    /** Whether the pipe holds its capacity or more (a writer should wait for it to drain). */
    isFull(): Promise<boolean>;
    /** How many characters the pipe buffers before it is full. */
    getCapacity(): Promise<number>;
    /** Wait until the pipe is no longer full (or has ended). */
    waitDrain(): Promise<void>;
    /** Queue a pipe_drain event for this pipe once it is no longer full, without waiting. */
    notifyDrain(): Promise<boolean>;
    /** Queue a pipe_readable event for this pipe once something can be read, without waiting. */
    notifyReadable(): Promise<boolean>;
    /** Tell the pipe that the pipe_data event it pushed last has been handled, so it pushes the next one. */
    acknowledge(): Promise<void>;
    /** Start or stop pushing what becomes readable as pipe_data events (data, or null at end of input) to this computer, instead of keeping it for read. */
    setFlowing(flowing: boolean): Promise<void>;
    /** Whether data is pushed as pipe_data events. */
    isFlowing(): Promise<boolean>;
    /** Close the pipe: readers get end of input once the buffered data is read. */
    end(): Promise<void>;
    /** Whether the pipe was closed with end. */
    isEnded(): Promise<boolean>;
    /** The number of characters waiting to be read. */
    getBuffered(): Promise<number>;
}

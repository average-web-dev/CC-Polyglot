interface PipeHandle {
    /** The id of this pipe, as carried by the pipe_data and pipe_readable events. */
    getId(): number;
    /** Wait until data is available and return it: everything buffered up to the next end of input. */
    read(): string | undefined;
    /** Return what can be read now, without waiting. */
    tryRead(): string | undefined;
    /** Write text. */
    write(data: string): boolean;
    /** Write bytes, taken as Latin-1, one character each (the terminal's character set); as write otherwise. */
    write(data: string | ArrayBufferView | ArrayBuffer): boolean;
    /** Whether the pipe holds its capacity or more (a writer should wait for it to drain). */
    isFull(): boolean;
    /** How many characters the pipe buffers before it is full. */
    getCapacity(): number;
    /** Wait until the pipe is no longer full (or has ended). */
    waitDrain(): void;
    /** Queue a pipe_drain event for this pipe once it is no longer full, without waiting. */
    notifyDrain(): boolean;
    /** Queue a pipe_readable event for this pipe once something can be read, without waiting. */
    notifyReadable(): boolean;
    /** Tell the pipe that the pipe_data event it pushed last has been handled, so it pushes the next one. */
    acknowledge(): void;
    /** Start or stop pushing what becomes readable as pipe_data events (data, or null at end of input) to this computer, instead of keeping it for read. */
    setFlowing(flowing: boolean): void;
    /** Whether data is pushed as pipe_data events. */
    isFlowing(): boolean;
    /** Close the pipe: readers get end of input once the buffered data is read. */
    end(): void;
    /** Whether the pipe was closed with end. */
    isEnded(): boolean;
    /** The number of characters waiting to be read. */
    getBuffered(): number;
}

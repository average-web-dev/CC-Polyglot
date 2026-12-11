/** The HTTP status code and reason phrase of a response. */
interface HttpStatus {
    /** The status code, e.g. 200. */
    code: number;
    /** The reason phrase, e.g. "OK". */
    message: string;
}

/** How a request ended, as await gives it: a response (a success, or the server's error status), or why there is none. */
interface HttpOutcome {
    /** The response, if the server answered. */
    response: HttpResponseHandle | null;
    /**
     * Why the request failed, absent for a success: the reason phrase of an error status, or what went wrong (a network
     * error, a timeout, a blocked address).
     */
    error: string | null;
}

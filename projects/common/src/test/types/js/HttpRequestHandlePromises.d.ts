/** `HttpRequestHandle` as returned through a `/promises` module: every method returns a promise. */
interface HttpRequestHandlePromises {
    readonly id: number;
    /** Abort the request, if it has not finished yet: the connection is closed, the request no longer counts towards the limit of ongoing requests and no http_success / http_failure event is queued for it. */
    abort(): Promise<boolean>;
    /** Wait until the request has finished, blocking the calling process: for languages whose programs wait without events (Lua's http.request). */
    await(): Promise<HttpOutcome>;
}

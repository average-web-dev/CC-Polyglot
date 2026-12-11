/** `HttpResponseHandle` as returned through a `/promises` module: every method returns a promise. */
interface HttpResponseHandlePromises extends ReadHandlePromises {
    /** Returns the response code and response message returned by the server. */
    getResponseCode(): Promise<HttpStatus>;
    /** Get an object containing the response's headers, in a format similar to that required by HTTPAPI.request. */
    getResponseHeaders(): Promise<Record<string, string>>;
}

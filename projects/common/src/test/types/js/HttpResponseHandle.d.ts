interface HttpResponseHandle extends ReadHandle {
    /** Returns the response code and response message returned by the server. */
    getResponseCode(): HttpStatus;
    /** Get a table containing the response's headers, in a format similar to that required by HTTPAPI.request. */
    getResponseHeaders(): Record<string, string>;
}

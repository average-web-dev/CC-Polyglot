interface HttpRequestHandle {
    readonly id: number;
    /** Abort the request, if it has not finished yet: the connection is closed, the request no longer counts towards the limit of ongoing requests and no http_success / http_failure event is queued for it. */
    abort(): boolean;
}

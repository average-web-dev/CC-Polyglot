---@meta

---How a request ended, as await gives it: a response (a success, or the server's error status), or why there is none.
---@class HttpOutcome
---@field response? HttpResponseHandle The response, if the server answered.
---@field error? string Why the request failed, absent for a success: the reason phrase of an error status, or what went wrong (a network error, a timeout, a blocked address).

-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta async

---Tasks and waiting without promises (20.L, Q23), after Neovim's vim.async: every entry point of a program (its main
---chunk, a listener, a timer callback) runs as a task, so `await` works everywhere.
---@class async
local async = {}

---A task: a function running as a coroutine of `async`.
---@class async.Task
---@field name string|nil The name given to `run`.
local Task = {}

---Call `fn(err, …)` when the task completes: `err` is nil on success.
---@param fn fun(err: any, ...: any)
function Task:onComplete(fn) end

---Let the task run on without its parent waiting for it.
---@return async.Task
function Task:detach() end

---Close the task: it fails with `ERR_TASK_CLOSED` at its next checkpoint.
---@param fn? fun(err: any, ...: any) Called when it is closed.
function Task:close(fn) end

---Whether the task has completed.
---@return boolean
function Task:completed() end

---Its status: "pending", "running", "suspended" or "completed".
---@return string
function Task:status() end

---Whether the task is being closed.
---@return boolean
function Task:isClosing() end

---The traceback of the task's coroutine.
---@param message? string
---@return string
function Task:traceback(message) end

---Raise the task's error in its parent instead of handing it to the waiting task.
---@return async.Task
function Task:raiseOnError() end

---Run `fn(…)` as a task: inside a task, a child of it.
---@param name string|fun(...: any): ... The task's name, or the function.
---@param fn? fun(...: any): ...
---@param ... any
---@return async.Task
function async.run(name, fn, ...) end

---Wait for a task, or for a function that takes an error-first callback (`argc`: the callback's position; without
---it, the callback comes last); its results, or its error raised.
---@param target async.Task|integer|function
---@param ... any
---@return any ...
function async.await(target, ...) end

---`await` without raising: `true, results…` or `false, err`.
---@param target async.Task|integer|function
---@param ... any
---@return boolean ok
---@return any ...
function async.pawait(target, ...) end

---A function that runs `fn` as a task and waits for it, with the callback at `argc`.
---@param argc integer
---@param fn function
---@return function
function async.wrap(argc, fn) end

---Sleep for `ms` milliseconds.
---@param ms number
function async.sleep(ms) end

---Wait for `task` at most `ms` milliseconds; after that it is closed and `ERR_TIMEOUT` raised.
---@param ms number
---@param task async.Task
---@return any ...
function async.timeout(ms, task) end

---Iterate over tasks as they complete: `index, err, results…`.
---@param tasks async.Task[]
---@return fun(): integer, any, ...
function async.iter(tasks) end

---A semaphore with `n` permits.
---@param n integer
---@return async.Semaphore
function async.semaphore(n) end

---@class async.Semaphore
local Semaphore = {}

---Take a permit, waiting for one.
function Semaphore:acquire() end

---Give a permit back.
function Semaphore:release() end

---Run `fn(…)` with a permit.
---@param fn function
---@param ... any
---@return any ...
function Semaphore:with(fn, ...) end

---Let other tasks run; raises `ERR_TASK_CLOSED` if this task is being closed.
function async.checkpoint() end

---Whether the current task is being closed.
---@return boolean
function async.isClosing() end

return async

---
module: async
group: Programs and processes
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# async

Waiting for work that finishes later, without blocking the process. The module differs between the languages:

- In **JavaScript**, which has `async` functions and `await`, it has one function: `run` runs a generator function as
  an async function, for code without `async` and `await`. Programs written in TypeScript, and modules that wait at
  their top level, have these natively. Every native module also has a promise flavour.
- In **Lua**, which has no promises, it is the model of *tasks* (after Neovim's `vim.async`). A task is a function
  running as a coroutine. Every entry point of a Lua program runs as a task: its main chunk, a listener, a timer
  callback. So a program can wait anywhere: for another task, for a function with a callback, for a timer. The forms
  of the `/async` modules (`fs/async`, `timers/async`) wait this way.

Tasks are structured: a task started inside another one is its child. A child starts at its parent's next
checkpoint, the parent ends only after its children, and a child that fails without being waited for fails its
parent and closes the other children. Closing a task is cooperative: the task fails with `ERR_TASK_CLOSED` at its next
checkpoint (a wait, or `checkpoint`), and the operation it waits for is closed first.

## run {#run}

Runs a function as a task, or, in JavaScript, a generator function as an async function: every promise it yields is
awaited, and the yield gives its value or fails with its reason; other values are given back as they are. JavaScript
gives a promise of the generator's result, or of the error it fails with. Lua gives the task; inside a task, the new
one is a child of it. A name may come first, for tracebacks.

## await {#await}

Waits for a task, or for a function that takes an error-first callback, and gives its results. A failure is raised.
For a function, a number before it says at which argument the callback goes (without it, last), and the remaining
arguments are passed to it.

## pawait {#pawait}

Waits as `await` does, without raising: gives `true` and the results, or `false` and the error.

## wrap {#wrap}

Turns a function that takes an error-first callback (at the given argument) into one that waits for it and gives its
results.

## sleep {#sleep}

Waits the given number of milliseconds.

## timeout {#timeout}

Waits for a task for at most the given number of milliseconds. After that the task is closed and an `ERR_TIMEOUT`
error raised.

## iter {#iter}

Goes through a list of tasks in the order they complete: each step gives the task's position in the list, its error
(nil when it succeeded) and its results.

## semaphore {#semaphore}

Makes a semaphore with the given number of permits, to limit how many tasks do something at the same time.

## checkpoint {#checkpoint}

Lets other tasks run. Raises `ERR_TASK_CLOSED` if the current task is being closed, so a long computation can stop
there.

## isClosing {#isClosing}

Whether the current task is being closed.

## Task {#Task}

A function running as a coroutine of the task model, as `run` returns it.

## Task.onComplete {#Task.onComplete}

Calls a function when the task completes, with its error (nil on success) and its results.

## Task.detach {#Task.detach}

Lets the task run on without its parent waiting for it. Gives the task.

## Task.close {#Task.close}

Closes the task: it fails with `ERR_TASK_CLOSED` at its next checkpoint. A function given is called once it is closed.

## Task.completed {#Task.completed}

Whether the task has completed.

## Task.status {#Task.status}

The task's state: `"pending"` (not started yet), `"running"`, `"suspended"` (waiting) or `"completed"`.

## Task.isClosing {#Task.isClosing}

Whether the task is being closed.

## Task.traceback {#Task.traceback}

The stack traceback of the task's coroutine, after an optional message.

## Task.raiseOnError {#Task.raiseOnError}

Makes the task's error be raised in its parent instead of being handed to whoever waits for it. Gives the task.

## Task.name {#Task.name}

The name the task was given by `run`, if any.

## Semaphore {#Semaphore}

A number of permits that tasks take and give back, as `semaphore` makes it.

## Semaphore.acquire {#Semaphore.acquire}

Takes a permit, waiting until one is free.

## Semaphore.release {#Semaphore.release}

Gives a permit back.

## Semaphore.with {#Semaphore.with}

Runs a function with a permit: takes one, calls the function with the given arguments, gives the permit back (also
when the function fails) and gives the function's results.

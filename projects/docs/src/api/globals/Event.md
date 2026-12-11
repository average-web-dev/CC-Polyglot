---
module: globals
class: Event
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Event

An event, as in a browser, but without a tree: an event reaches only the target it is dispatched to, so it neither
captures nor bubbles.

## Event {#Event}

Makes an event of a type, optionally one that bubbles, can be cancelled or is composed (flags that are kept, though
there is no tree).

## type {#Event.type}

The type of the event (`abort`, `message`, …).

## target {#Event.target}

The target the event was dispatched to, or nothing before that.

## currentTarget {#Event.currentTarget}

The target whose listeners are being called: the same as `target` during a dispatch, nothing afterwards.

## eventPhase {#Event.eventPhase}

The phase of the dispatch: 2 (at the target) during it, 0 otherwise.

## bubbles {#Event.bubbles}

Whether the event was made to bubble.

## cancelable {#Event.cancelable}

Whether the event can be cancelled.

## composed {#Event.composed}

Whether the event was made composed.

## defaultPrevented {#Event.defaultPrevented}

Whether a listener cancelled the event (only an event that can be cancelled).

## isTrusted {#Event.isTrusted}

Whether the system made the event: always false.

## timeStamp {#Event.timeStamp}

When the event was made, in milliseconds since 1970.

## composedPath {#Event.composedPath}

The targets of the dispatch: the current target during it, else an empty list.

## preventDefault {#Event.preventDefault}

Cancels the event, if it can be cancelled.

## stopPropagation {#Event.stopPropagation}

Stops the event from going further: without a tree, it does nothing more than mark it.

## stopImmediatePropagation {#Event.stopImmediatePropagation}

Stops calling the target's remaining listeners for this event.

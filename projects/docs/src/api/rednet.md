---
module: rednet
group: Network
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# rednet

<!-- seed -->

## on {#on}

<!-- seed -->
Call `listener` for every message that nobody is `receive`ing; it replaces the queue.

## off {#off}

<!-- seed -->


## host {#host}

<!-- seed -->
Answer lookups for `protocol` as `name` (keeps the program alive).

## unhost {#unhost}

<!-- seed -->


## send {#send}

<!-- seed -->
Send a message to a computer (id or hostname). Resolves to whether it went out, not whether it arrived.

## broadcast {#broadcast}

<!-- seed -->
Send a message to every computer in range (and to this computer's other programs).

## receive {#receive}

<!-- seed -->
The next message: from the queue, or as it arrives; null after `timeout`.

## lookup {#lookup}

<!-- seed -->
Find who hosts `protocol` as `name` (the first answer, or undefined), or everybody that hosts it (an array).

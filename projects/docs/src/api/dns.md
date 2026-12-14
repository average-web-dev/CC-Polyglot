---
module: dns
group: Network
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# dns

Names for computers, as Node.js's `dns` has them for hosts: a hostname becomes a computer's id. A name is tried as an
id, as `localhost`, as this computer's hostname (`/etc/hostname`), in `/etc/hosts`, and then by asking the network,
where every computer answers for its own name (port 53). The module calls back; its promise flavour is `dns/promises`.

In Lua the flavour that waits is `dns/async` (`dns.async`), and `resolve` waits in the calling task; `lookup`'s
callback runs as a task of its own.

## lookup {#lookup}

The id of a hostname, with family 0 (there are no IP families), or every answer (waiting for the whole timeout). Waits
for the network at most a timeout (`net.timeout`, 1 second by default).

## resolve {#resolve}

The ids of a hostname, as `lookup` finds them.

## promises {#promises}

The promise flavour, `dns/promises`.

## LookupOptions {#LookupOptions}

How `lookup` asks.

- `all` (boolean, optional): give every answer, as a list, waiting for the whole timeout, instead of the first.
- `timeout` (number, optional): how long to wait for the network, in seconds; the `net.timeout` setting (1) if not
  given.

## LookupAddress {#LookupAddress}

An answer of `lookup`.

- `address` (string): the computer's id, as a string.
- `family` (number): always 0, as there are no address families.

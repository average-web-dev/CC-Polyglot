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

## lookup {#lookup}

The id of a hostname, with family 0 (there are no IP families), or every answer (waiting for the whole timeout). Waits
for the network at most a timeout (`net.timeout`, 1 second by default).

## resolve {#resolve}

The ids of a hostname, as `lookup` finds them.

## promises {#promises}

The promise flavour, `dns/promises`.

## LookupOptions {#LookupOptions}

<!-- seed -->
- `all` (boolean, optional): Return every answer (waits for the whole timeout) as an array.
- `timeout` (number, optional): Seconds to wait for the network (default `net.timeout`, 1).

## LookupAddress {#LookupAddress}

<!-- seed -->
- `address` (string): The computer's id, as a string.
- `family` (`0`): Always 0: there are no IP families.

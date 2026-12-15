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

Lua has LuaSocket's form (`socket.dns`): `toip` gives a name's id, or nil and the error, and waits in the calling task
(the process's other tasks run meanwhile); `gethostname` gives this computer's own name. `dns/async` (`dns.async`) has
the same functions.

## lookup {#lookup}

The id of a hostname, with family 0 (there are no IP families), or every answer (waiting for the whole timeout). Waits
for the network at most a timeout (`net.timeout`, 1 second by default).

## resolve {#resolve}

The ids of a hostname, as `lookup` finds them.

## toip {#toip}

In Lua: the id of a name and what was found (`DnsInfo`), or nil and the error (`ENOTFOUND`) when no computer has the
name; `lookup` and `resolve` in one. Takes the options of `lookup`.

## gethostname {#gethostname}

In Lua: this computer's hostname, from `/etc/hostname`, else its label or `computer-<id>`.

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

## DnsInfo {#DnsInfo}

What Lua's `toip` found besides the first id.

- `name` (string): the name asked for.
- `ids` (list of integers): the ids of the computers with the name; every one that answered with `all`.

---
title: Allowing access to local IPs
description: Let computers reach HTTP servers on your own machine or network, for example to test a program.
---

<!--
SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Allowing access to local IPs
To keep the computers away from services that are not meant for them, `fetch`, `WebSocket` and the programs that use
them (`wget`, `curl`) may not reach private addresses: `localhost`, `192.168.0.0/16` and the other local ranges. A
request to one of them fails. To test a program against an HTTP server on your own machine, you can allow them in the
server config.

The config is `serverconfig/cc_polyglot-server.toml` in the world folder, in single player as on a server. It contains a
list of rules:

```toml
[[http.rules]]
	#The magic "$private" host matches all private address ranges, such as localhost and 192.168.0.0/16.
	#This rule prevents computers accessing internal services, and is strongly recommended.
	host = "$private"
	#Deny all requests to private IP addresses.
	action = "deny"

[[http.rules]]
	#The wildcard "*" rule matches all remaining hosts.
	host = "*"
	#Allow all non-denied hosts.
	action = "allow"
	# … limits for the allowed requests
```

The rules are checked in order and the first that matches a request decides. Remove the rule with
`host = "$private"` (or change its `action` to `"allow"`), save the file and restart the world or the server.

A narrower rule is safer than allowing every private address. To allow only one port of your own machine, put a rule in
front of the `$private` one:

```toml
[[http.rules]]
	host = "127.0.0.1"
	port = 8080
	action = "allow"
```

Do this only on a world or server where you trust every player: with access to private addresses, a computer can reach
every service on the server's machine and its network, such as a router's admin page.

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# url

## parse {#parse}

```lua
local url = require('url')

local u = assert(url.parse('https://Example.com:8443/a/../b?x=1#top'))
print(u.host, u.port, u.path, u.query)   -- example.com  8443  /b  x=1
```

## build {#build}

```lua
local url = require('url')

print(url.build({ scheme = 'https', host = 'example.com', path = '/a b', query = 'q=1' }))
-- https://example.com/a%20b?q=1
```

## absolute {#absolute}

```lua
local url = require('url')

print(url.absolute('https://example.com/docs/a.html', '../img/b.png'))   -- https://example.com/img/b.png
```

## escape {#escape}

```lua
local url = require('url')

print('https://example.com/search?q=' .. url.escape('fish & chips'))   -- ...?q=fish%20%26%20chips
```

## unescape {#unescape}

```lua
local url = require('url')

print(url.unescape('fish%20%26%20chips'))   -- fish & chips
```

## parseQuery {#parseQuery}

```lua
local url = require('url')

local q = url.parseQuery('?tag=a&tag=b&page=2')
print(q.page, q.tag[1], q.tag[2])   -- 2  a  b
```

## buildQuery {#buildQuery}

```lua
local url = require('url')

print(url.buildQuery({ page = 2, tag = { 'a', 'b' } }))   -- page=2&tag=a&tag=b
```

## UrlParts {#UrlParts}

```lua
local url = require('url')

local u = assert(url.parse('ftp://me@files.example.com/pub'))
print(u.scheme, u.user, u.origin)   -- ftp  me  ftp://files.example.com
```

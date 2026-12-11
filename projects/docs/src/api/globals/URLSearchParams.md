---
module: globals
class: URLSearchParams
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# URLSearchParams

A list of name and value pairs in the form encoding of URLs (`a=1&b=2`). The parameters of a URL are live: changing
them changes the URL's query.

## URLSearchParams {#URLSearchParams}

Makes the list from a query text (with or without the question mark), from pairs, or from an object's keys and values.

## size {#URLSearchParams.size}

The number of pairs.

## append {#URLSearchParams.append}

Adds a pair at the end.

## delete {#URLSearchParams.delete}

Removes all pairs of a name (and of a value, when one is given).

## get {#URLSearchParams.get}

The value of the first pair of a name, or nothing.

## getAll {#URLSearchParams.getAll}

The values of every pair of a name.

## has {#URLSearchParams.has}

Whether there is a pair of a name (and of a value, when one is given).

## set {#URLSearchParams.set}

Sets the first pair of a name to a value and removes the others of that name; adds a pair when there is none.

## sort {#URLSearchParams.sort}

Sorts the pairs by name, keeping the order of pairs with the same name.

## forEach {#URLSearchParams.forEach}

Calls a function with every pair's value and name.

## keys {#URLSearchParams.keys}

The names of the pairs.

## values {#URLSearchParams.values}

The values of the pairs.

## entries {#URLSearchParams.entries}

The pairs.

## toString {#URLSearchParams.toString}

The pairs in the form encoding, without a question mark.

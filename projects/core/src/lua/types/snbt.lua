-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta snbt

---Minecraft's stringified NBT (after lua-cjson, as `json`): what `data get` prints and what `/give` and `/summon` take,
---read as Minecraft 1.21.1 reads it.
---@class SnbtModule
local snbt = {}

---A byte, int or long array for `encode`, made by `snbt.byteArray`, `intArray` or `longArray`.
---@class SnbtArray
---@field kind "byte"|"int"|"long"
---@field values integer[]

---Read SNBT text: a compound, list, array, string or number. Compounds are tables, lists and arrays tables with
---`json.array_mt`, every number a number, `true` / `false` the bytes 1 / 0; a word that is no number (or a number out
---of its type's range) is a string, as in Minecraft. Text Minecraft would reject raises a SyntaxError
---(`ERR_SNBT_SYNTAX`) with the `position` (a byte, from 1).
---@param text string
---@return any
function snbt.decode(text) end

---Write a value as SNBT that Minecraft reads back: tables with keys 1..n (or `json.array_mt`, `json.empty_array`) as
---lists of one type (numbers all as ints, longs or doubles), other tables as compounds (keys sorted), strings quoted,
---booleans as bytes, arrays of `byteArray` / `intArray` / `longArray` as arrays. nil, `json.null`, functions, cycles
---and lists of mixed types raise a TypeError, NaN and the infinities a RangeError (`ERR_SNBT_ENCODE`).
---@param value any
---@return string
function snbt.encode(value) end

---A byte array for `encode` (`[B;…]`): whole numbers from -128 to 255 (128 to 255 written as their signed byte).
---@param values integer[]
---@return SnbtArray
function snbt.byteArray(values) end

---An int array for `encode` (`[I;…]`): whole numbers in an int's range.
---@param values integer[]
---@return SnbtArray
function snbt.intArray(values) end

---A long array for `encode` (`[L;…]`): whole numbers (exact up to 2^53, as Lua's numbers are).
---@param values integer[]
---@return SnbtArray
function snbt.longArray(values) end

return snbt

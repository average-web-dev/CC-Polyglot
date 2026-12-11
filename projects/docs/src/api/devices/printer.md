---
module: devices/printer
group: Device types
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# printer

A printer: it prints text on pages from its paper and ink. Positions on a page count from 0, the top left
cell being (0, 0). Everything but the levels needs a page being printed.

## write {#write}

Writes text on the page at the cursor.

## getCursorPos {#getCursorPos}

Where the cursor is on the page.

## setCursorPos {#setCursorPos}

Moves the cursor on the page.

## getPageSize {#getPageSize}

The size of the page, in characters.

## newPage {#newPage}

Starts a new page, outputting the page being printed first. Fails with `ERR_PRINTER_NO_INK`, `ERR_PRINTER_NO_PAPER` or `ERR_PRINTER_FULL` (the output tray is full).

## endPage {#endPage}

Finishes the page and puts it into the output tray. Fails with `ERR_PRINTER_NO_PAGE` when no page is being printed and `ERR_PRINTER_FULL` when the tray is full.

## setPageTitle {#setPageTitle}

Sets the title of the page, or clears it.

## getInkLevel {#getInkLevel}

How much ink is left.

## getPaperLevel {#getPaperLevel}

How much paper is left.

## PageSize {#PageSize}

The size of a page.

- `width` (number): its width in characters.
- `height` (number): its height in lines.

// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.doclet;

import java.util.List;

/**
 * An enum, which scripts see as one of its constants' names in lower case.
 *
 * @param name   The simple name.
 * @param doc    Its documentation.
 * @param values The values scripts pass and get, in declaration order.
 */
public record EnumDef(String name, Doc doc, List<String> values) {
}

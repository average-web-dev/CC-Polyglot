// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.config;

/**
 * Which Option keys are Alt on macOS. macOS composes a character from every Option+key (Option+L = {@code @} on German
 * keyboards, Option+B = {@code ∫} on US ones), so a computer would never see Alt+key: an Option key used as Alt types the
 * key's own character instead, as an Alt shortcut (like kitty's {@code macos_option_as_alt}).
 */
public enum MacOptionAsAlt {
    /** Both Option keys type the characters macOS composes. */
    NONE,
    /** The left Option key is Alt; the right one types characters. */
    LEFT,
    /** The right Option key is Alt; the left one types characters. */
    RIGHT,
    /** Both Option keys are Alt. */
    BOTH,
}

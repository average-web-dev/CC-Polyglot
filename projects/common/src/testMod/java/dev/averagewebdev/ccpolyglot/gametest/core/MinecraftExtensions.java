// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest.core;

import net.minecraft.client.Minecraft;

/**
 * Extensions to {@link Minecraft}, injected via mixin.
 */
public interface MinecraftExtensions {
    boolean cc_polyglot$isRenderingStable();
}

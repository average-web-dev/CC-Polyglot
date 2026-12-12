// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.mixin.gametest;

import net.minecraft.gametest.framework.GameTestInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(GameTestInfo.class)
public interface GameTestInfoAccessor {
    @Invoker("getTick")
<<<<<<< HEAD
    long cc_polyglot$getTick();
=======
    int computercraft$getTick();
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
}

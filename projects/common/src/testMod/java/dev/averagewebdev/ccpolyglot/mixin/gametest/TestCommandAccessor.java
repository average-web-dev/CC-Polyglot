// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.mixin.gametest;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.TestCommand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(TestCommand.class)
public interface TestCommandAccessor {
    @Invoker
    static int callExportTestStructure(CommandSourceStack source, String structure) {
        return 0;
    }
}

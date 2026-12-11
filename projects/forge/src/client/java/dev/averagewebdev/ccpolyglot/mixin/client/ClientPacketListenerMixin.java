// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.mixin.client;

import dev.averagewebdev.ccpolyglot.shared.command.CommandCCPolyglot;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.neoforged.neoforge.client.ClientCommandHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Allows triggering CC: Polyglot's client commands from chat components events.
 */
@Mixin(ClientPacketListener.class)
class ClientPacketListenerMixin {
    @Inject(method = "sendUnsignedCommand", at = @At("HEAD"), cancellable = true)
    void commandUnsigned(String command, CallbackInfoReturnable<Boolean> ci) {
        if (command.startsWith(CommandCCPolyglot.CLIENT_OPEN_FOLDER) && ClientCommandHandler.runCommand(command)) {
            ci.setReturnValue(true);
        }
    }
}

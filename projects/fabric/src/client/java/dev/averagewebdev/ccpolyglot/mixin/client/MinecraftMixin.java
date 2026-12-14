// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.mixin.client;

import dev.averagewebdev.ccpolyglot.client.ClientHooks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
class MinecraftMixin {
    @Inject(method = "updateLevelInEngines", at = @At("HEAD"))
    @SuppressWarnings("unused")
    private void updateLevelInEngines(ClientLevel screen, CallbackInfo ci) {
        ClientHooks.onWorldUnload();
    }

    // Only a click into the air resets the attack strength in startAttack itself (NeoForge's LeftClickEmpty is there).
    @Inject(method = "startAttack", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;resetAttackStrengthTicker()V"))
    @SuppressWarnings("unused")
    private void startAttackMiss(CallbackInfoReturnable<Boolean> cir) {
        ClientHooks.onEmptyLeftClick();
    }

    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;Z)V", at = @At("HEAD"))
    @SuppressWarnings("unused")
    private void disconnect(Screen screen, boolean keepResourcePacks, CallbackInfo ci) {
        ClientHooks.onDisconnect();
    }
}

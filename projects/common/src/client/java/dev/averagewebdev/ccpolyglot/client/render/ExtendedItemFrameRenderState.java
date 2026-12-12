// SPDX-FileCopyrightText: 2025 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.media.items.PrintoutData;
import dev.averagewebdev.ccpolyglot.shared.media.items.PrintoutItem;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.ItemFrameRenderState;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Additional render state attached to a {@link ItemFrameRenderState}.
 *
 * @see dev.averagewebdev.ccpolyglot.client.ClientHooks#onRenderItemFrame(PoseStack, SubmitNodeCollector, ItemFrameRenderState, ExtendedItemFrameRenderState)
 */
public class ExtendedItemFrameRenderState {
    public @Nullable PrintoutData printoutData;
    public boolean isBook;

    /**
     * Set up the render state from the {@link ItemFrame}'s {@link ItemStack}.
     *
     * @param stack The item frame's item.
     */
    public void setup(ItemStack stack) {
        if (stack.getItem() instanceof PrintoutItem) {
            printoutData = PrintoutData.getOrEmpty(stack);
            isBook = stack.getItem() == ModRegistry.Items.PRINTED_BOOK.get();
        } else {
            printoutData = null;
            isBook = false;
        }
    }
}

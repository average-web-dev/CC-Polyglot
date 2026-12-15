// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.pocket;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketModuleContents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.Comparator;
import java.util.List;

/**
 * A pocket computer's modules as their inventory icons in the bottom bar, left of the light (#97 P6): in the held view
 * and on the lectern, one per filled slot in slot order, as many as fit.
 * <p>
 * Both views draw in a space whose y axis points down, so a row is laid out like text.
 */
public final class PocketModuleIcons {
    /** How flat an icon is pressed onto the bar. */
    private static final float DEPTH = 0.01f;

    private PocketModuleIcons() {
    }

    /**
     * The items of a pocket computer's modules, in slot order.
     *
     * @param pocket The pocket computer.
     * @return The modules' items.
     */
    public static List<ItemStack> items(ItemStack pocket) {
        return pocket.getOrDefault(ModRegistry.DataComponents.POCKET_MODULES.get(), PocketModuleContents.EMPTY).modules().stream()
            .sorted(Comparator.comparingInt(PocketModuleContents.Entry::slot))
            .map(x -> x.module().getUpgradeItem())
            .filter(x -> !x.isEmpty())
            .toList();
    }

    /**
     * How many icons fit into a row.
     *
     * @param room The row's length.
     * @param size An icon's size.
     * @param gap  The gap between two icons.
     * @return The number of icons that fit.
     */
    public static int fitting(float room, float size, float gap) {
        return room < size ? 0 : (int) ((room - size) / (size + gap)) + 1;
    }

    /**
     * Draw a pocket computer's module icons in a row ending at {@code right}, the first module nearest the light.
     *
     * @param transform The pose, y pointing down.
     * @param buffers   The buffers to draw to.
     * @param pocket    The pocket computer.
     * @param left      Where the row may start.
     * @param right     Where the row ends.
     * @param top       The top of the icons.
     * @param size      An icon's size.
     * @param gap       The gap between two icons.
     * @param z         How far in front of the bar the icons lie, its sign the side the viewer is on.
     * @param light     The light to draw them in.
     */
    public static void render(
        PoseStack transform, MultiBufferSource buffers, ItemStack pocket,
        float left, float right, float top, float size, float gap, float z, int light
    ) {
        var items = items(pocket);
        var count = Math.min(items.size(), fitting(right - left, size, gap));
        var itemRenderer = Minecraft.getInstance().getItemRenderer();
        for (var i = 0; i < count; i++) {
            var x = right - size - i * (size + gap);
            transform.pushPose();
            transform.translate(x + size / 2, top + size / 2, z);
            // The y axis points down: turn the icon upright, and its front to the viewer.
            transform.scale(size, -size, size * DEPTH * Math.signum(z));
            itemRenderer.renderStatic(items.get(i), ItemDisplayContext.GUI, light, OverlayTexture.NO_OVERLAY, transform, buffers, null, 0);
            transform.popPose();
        }
    }
}

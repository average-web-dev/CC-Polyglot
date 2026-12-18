// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.turtle;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Where a turtle's module slots sit on its head (#97 P6): one button per slot in a square grid on the top face, a slot's
 * module as its inventory icon lying on the button. Read from the front, the slots run left to right, back to front.
 * <p>
 * All positions are in the turtle's model space (blocks, the front at {@code z = 2/16}, the top at {@code y = 14/16}).
 */
public final class ModuleIcons {
    /** The model of a button, a 16 × 2 × 16 slab scaled to the button's size. */
    public static final ResourceLocation BUTTON_MODEL = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "block/turtle_module_button");

    /** The most slots drawn; the head has no room for more. */
    public static final int MAX_DRAWN = 16;

    private static final float PIXEL = 1 / 16f;
    /** The square the grid fills on the 12 × 11 top face, centred on it. */
    private static final float AREA = 10 * PIXEL;
    private static final float AREA_MAX_X = 13 * PIXEL;
    private static final float AREA_MAX_Z = 12.5f * PIXEL;
    private static final float TOP = 14 * PIXEL;
    /** How much of a button the icon covers. */
    private static final float ICON_SCALE = 0.75f;
    /** Just behind the turtle's backpack, where an item on the back hangs. */
    private static final float BACK_Z = 15.5f * PIXEL;
    /** How flat an icon is pressed onto its button. */
    private static final float ICON_DEPTH = 0.01f;

    private ModuleIcons() {
    }

    /**
     * One slot's place on the head.
     *
     * @param slot    The module slot.
     * @param centreX The button's centre across the turtle.
     * @param centreZ The button's centre from front to back.
     * @param size    The button's edge.
     */
    public record Cell(int slot, float centreX, float centreZ, float size) {
        /**
         * The button's transformation: {@link #BUTTON_MODEL} scaled to the button, lying on the top face.
         *
         * @return The transformation of the button model's space.
         */
        public Matrix4f buttonTransform() {
            var scale = size;
            return new Matrix4f()
                .translate(centreX - size / 2, TOP, centreZ - size / 2)
                .scale(scale);
        }

        /**
         * The icon's transformation, before the item's own GUI transformation: an inventory icon lying on the button,
         * its top towards the turtle's back, pressed flat.
         *
         * @return The transformation of the icon's space, centred as the item renderer centres an item.
         */
        public Matrix4f iconTransform() {
            var icon = size * ICON_SCALE;
            var buttonTop = TOP + size * 2 * PIXEL;
            return new Matrix4f()
                .translate(centreX, buttonTop + 0.002f, centreZ)
                .rotate(Axis.YP.rotationDegrees(180))
                .rotate(Axis.XP.rotationDegrees(-90))
                .scale(icon, icon, icon * ICON_DEPTH);
        }
    }

    /**
     * The grid for a number of module slots: 2 × 2 up to 4 slots, 3 × 3 up to 9, else 4 × 4, where slots after the
     * {@linkplain #MAX_DRAWN 16th} are not drawn.
     *
     * @param slots The number of module slots.
     * @return The cells, by slot.
     */
    public static List<Cell> layout(int slots) {
        var drawn = Math.min(Math.max(slots, 0), MAX_DRAWN);
        if (drawn == 0) return List.of();

        var columns = drawn <= 4 ? 2 : drawn <= 9 ? 3 : 4;
        var pitch = AREA / columns;
        var gap = (columns == 4 ? 0.5f : 1) * PIXEL;
        var size = pitch - gap;

        var cells = new ArrayList<Cell>(drawn);
        for (var slot = 0; slot < drawn; slot++) {
            var column = slot % columns;
            var row = slot / columns;
            // Seen from the front the turtle's left (+x) is on the viewer's left and its back (+z) at the top.
            cells.add(new Cell(slot, AREA_MAX_X - pitch * (column + 0.5f), AREA_MAX_Z - pitch * (row + 0.5f), size));
        }
        return cells;
    }

    /**
     * Where the module worn on the back is drawn, when its look has no back model (#97 P6): as an item frame on the
     * back would show it, a flat item 8 × 8 pixels, before the item's own {@linkplain ItemDisplayContext#FIXED fixed}
     * transformation.
     *
     * @return The transformation of the item's space, centred as the item renderer centres an item.
     */
    public static Matrix4f backTransform() {
        return new Matrix4f()
            .translate(8 * PIXEL, 9.5f * PIXEL, BACK_Z)
            .rotate(Axis.YP.rotationDegrees(180))
            .scale(0.5f);
    }

    /**
     * Where the item of a module with a body look is drawn: filling the turtle's body, (2, 2, 2)–(14, 14, 13).
     *
     * @return The transformation of the item's space (0–1), before the item renderer's centring.
     */
    public static Matrix4f bodyTransform() {
        return new Matrix4f().translate(2 * PIXEL, 2 * PIXEL, 2 * PIXEL).scale(12 * PIXEL, 12 * PIXEL, 11 * PIXEL);
    }

    /**
     * An item's display transformation and the item renderer's centring, as one matrix, to bake the item into a
     * model.
     *
     * @param transform One of the item model's display transformations.
     * @return The matrix the item renderer would apply.
     */
    public static Matrix4f displayTransform(ItemTransform transform) {
        var stack = new PoseStack();
        transform.apply(false, stack);
        stack.translate(-0.5f, -0.5f, -0.5f);
        return new Matrix4f(stack.last().pose());
    }
}

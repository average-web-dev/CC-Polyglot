// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.turtle;

import com.mojang.math.Transformation;
import dev.averagewebdev.ccpolyglot.api.client.TransformedModel;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.client.platform.ClientPlatformHelper;
import dev.averagewebdev.ccpolyglot.client.turtle.look.TurtleLooks;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

/**
 * How the item in a turtle's hand is drawn at its side: an item with a {@linkplain TurtleLooks look} of its own by that
 * look's model, a block item as a small block, anything else as a flat item, as tools always were. The placed turtle
 * draws the latter two through the item renderer ({@link #placement}); the turtle as an item bakes them ({@link #model}).
 */
public final class HandModels {
    private static final Transformation LEFT = flatTransform(-0.4065f);
    private static final Transformation RIGHT = flatTransform(0.4065f);

    private HandModels() {
    }

    private static Transformation flatTransform(float offset) {
        var matrix = new Matrix4f();
        matrix.set(new float[]{
            0.0f, 0.0f, -1.0f, 1.0f + offset,
            1.0f, 0.0f, 0.0f, 0.0f,
            0.0f, -1.0f, 0.0f, 1.0f,
            0.0f, 0.0f, 0.0f, 1.0f,
        });
        matrix.transpose();
        return new Transformation(matrix);
    }

    /**
     * Where an item without a {@linkplain TurtleLooks look} of its own sits in a turtle's hand, as a transformation of
     * the item's model space: a small block or flat at the side.
     *
     * @param stack The item, not empty.
     * @param hand  The hand.
     * @return The transformation.
     */
    public static Transformation placement(ItemStack stack, TurtleSide hand) {
        if (TurtleEquipmentModeller.isSmallBlock(stack)) return TurtleEquipmentModeller.blockTransform(hand);
        return hand == TurtleSide.LEFT ? LEFT : RIGHT;
    }

    /**
     * The baked model of a hand's item, for the turtle drawn as an item.
     *
     * @param stack The item, not empty.
     * @param hand  The hand.
     * @return Its model at that side.
     */
    public static TransformedModel model(ItemStack stack, TurtleSide hand) {
        var side = TurtleEquipmentModeller.sideModel(stack, hand);
        if (side != null) return side;

        var model = Minecraft.getInstance().getItemRenderer().getItemModelShaper().getItemModel(stack);
        if (stack.hasFoil()) model = ClientPlatformHelper.get().createdFoiledModel(model);
        return new TransformedModel(model, hand == TurtleSide.LEFT ? LEFT : RIGHT);
    }
}

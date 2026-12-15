// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.turtle;

import com.mojang.math.Transformation;
import dev.averagewebdev.ccpolyglot.api.client.TransformedModel;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.client.platform.ClientPlatformHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

/**
 * How the item in a turtle's hand is drawn at its side: a block or a store with a model of its own as
 * {@link TurtleEquipmentModeller#sideModel} draws it, anything else as a flat item, as tools always were.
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
     * The model of a hand's item.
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

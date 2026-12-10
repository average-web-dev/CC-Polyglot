// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.turtle;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.client.TransformedModel;
import dev.averagewebdev.ccpolyglot.api.client.turtle.TurtleUpgradeModeller;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleStorage;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import org.jspecify.annotations.Nullable;

import java.util.stream.Stream;

/**
 * {@link TurtleUpgradeModeller} for {@link TurtleStorage}: a shulker box on the turtle's side, in the box's colour.
 */
public final class TurtleStorageModeller implements TurtleUpgradeModeller<TurtleStorage> {
    /**
     * The name of the models of a shulker box on a turtle, without the {@code _left} / {@code _right} suffix.
     *
     * @param item The shulker box.
     * @return The model name ({@code block/turtle_white_shulker_box}).
     */
    public static String modelName(Item item) {
        return "block/turtle_" + BuiltInRegistries.ITEM.getKey(item).getPath();
    }

    private static ResourceLocation model(Item item, TurtleSide side) {
        return ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, modelName(item) + (side == TurtleSide.LEFT ? "_left" : "_right"));
    }

    @Override
    public TransformedModel getModel(TurtleStorage upgrade, @Nullable ITurtleAccess turtle, TurtleSide side, DataComponentPatch data) {
        var item = upgrade.getCraftingItem().getItem();
        if (!TurtleStorage.SHULKER_BOXES.contains(item)) return TurtleUpgradeModeller.<TurtleStorage>flatItem().getModel(upgrade, turtle, side, data);
        return TransformedModel.of(model(item, side));
    }

    @Override
    public Stream<ResourceLocation> getDependencies() {
        return TurtleStorage.SHULKER_BOXES.stream().flatMap(item -> Stream.of(model(item, TurtleSide.LEFT), model(item, TurtleSide.RIGHT)));
    }
}

// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.data.client;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.client.turtle.TurtleEquipmentModeller;
import dev.averagewebdev.ccpolyglot.client.turtle.look.TurtleLook;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleEquipment;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

import java.util.Optional;
import java.util.function.BiConsumer;

/**
 * Our own {@link TurtleLook}s: shulker boxes and the tank as slabs in the turtle's hands, shulker boxes as a box on its
 * back.
 */
public final class TurtleLookProvider {
    private TurtleLookProvider() {
    }

    public static void addLooks(BiConsumer<ResourceLocation, TurtleLook> out) {
        for (var shulker : TurtleEquipment.SHULKER_BOXES) {
            var model = TurtleEquipmentModeller.shulkerModel(shulker);
            add(out, shulker, slabs(model).withBack(TurtleEquipmentModeller.backModel(model)));
        }
        add(out, ModRegistry.Items.TANK.get(), slabs(TurtleEquipmentModeller.TANK_MODEL));
    }

    private static TurtleLook slabs(String model) {
        var hand = new TurtleLook.Hand(
            TurtleEquipmentModeller.slabModel(model, TurtleSide.LEFT),
            TurtleEquipmentModeller.slabModel(model, TurtleSide.RIGHT)
        );
        return new TurtleLook(Optional.of(hand), Optional.empty(), Optional.empty());
    }

    private static void add(BiConsumer<ResourceLocation, TurtleLook> out, Item item, TurtleLook look) {
        var id = BuiltInRegistries.ITEM.getKey(item);
        out.accept(ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, id.getNamespace() + "/" + id.getPath()), look);
    }
}

// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.turtle;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.client.TransformedModel;
import dev.averagewebdev.ccpolyglot.api.client.turtle.TurtleUpgradeModeller;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData;
import dev.averagewebdev.ccpolyglot.client.turtle.look.TurtleLooks;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleEquipment;
import com.mojang.math.Transformation;
import dev.averagewebdev.ccpolyglot.impl.client.ClientPlatformHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

import java.util.stream.Stream;

/**
 * {@link TurtleUpgradeModeller} for {@link TurtleEquipment}: a shulker box or our tank as a slab on the turtle's side,
 * another block item as a small copy of its model at the side, any other item flat, like a tool.
 */
public final class TurtleEquipmentModeller implements TurtleUpgradeModeller<TurtleEquipment> {
    /** The name of the models of our tank on a turtle, without the {@code _left} / {@code _right} suffix. */
    public static final String TANK_MODEL = "block/turtle_tank";

    /**
     * The name of the models of a shulker box on a turtle, without the {@code _left} / {@code _right} suffix.
     *
     * @param item The shulker box.
     * @return The model name ({@code block/turtle_white_shulker_box}).
     */
    public static String shulkerModel(Item item) {
        return "block/turtle_" + BuiltInRegistries.ITEM.getKey(item).getPath();
    }

    /** The edge of the small block, in blocks. */
    private static final float BLOCK_SIZE = 6 / 16f;
    private static final Transformation LEFT_BLOCK = blockTransform(-3.5f / 16);
    private static final Transformation RIGHT_BLOCK = blockTransform(13.5f / 16);

    private static Transformation blockTransform(float x) {
        // Centred on the turtle's side like the slabs; half a pixel inside the turtle, so there is no gap.
        var matrix = new Matrix4f()
            .translate(x, (8.5f / 16) - BLOCK_SIZE / 2, (7.5f / 16) - BLOCK_SIZE / 2)
            .scale(BLOCK_SIZE);
        return new Transformation(matrix);
    }

    private static ResourceLocation model(String name, TurtleSide side) {
        return ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, name + (side == TurtleSide.LEFT ? "_left" : "_right"));
    }

    /**
     * The model of an item at a turtle's side, if it has one of its own: its {@linkplain TurtleLooks look}'s hand model
     * (the slab of a shulker box or tank), else a small copy of a block's model.
     *
     * @param item The item.
     * @param side The side.
     * @return The model, or {@code null} to draw the item flat.
     */
    public static @Nullable TransformedModel sideModel(ItemStack item, TurtleSide side) {
        var hand = TurtleLooks.of(item).hand();
        if (hand.isPresent()) return TransformedModel.of(hand.get().model(side));
        return blockModel(item, side);
    }

    /**
     * The model of an item worn on the turtle's back (#97 P6), named after its slab models.
     *
     * @param name The slab models' name, as {@link #shulkerModel} gives it.
     * @return The back model.
     */
    public static ResourceLocation backModel(String name) {
        return ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, name + "_back");
    }

    /**
     * The model of a slab at a turtle's side, as the looks of shulker boxes and the tank name them.
     *
     * @param name The model's name without the side suffix, such as {@link #TANK_MODEL}.
     * @param side The side.
     * @return The model id.
     */
    public static ResourceLocation slabModel(String name, TurtleSide side) {
        return model(name, side);
    }

    /** A block item's model, small at the turtle's side, or {@code null} for an item drawn flat. */
    private static @Nullable TransformedModel blockModel(ItemStack item, TurtleSide side) {
        if (!(item.getItem() instanceof BlockItem blockItem)) return null;
        var minecraft = Minecraft.getInstance();
        var model = minecraft.getItemRenderer().getItemModelShaper().getItemModel(item);
        // An item drawn by its own renderer (a chest, a modded machine) has no quads: use its block's model instead.
        if (model.isCustomRenderer()) model = minecraft.getBlockRenderer().getBlockModel(blockItem.getBlock().defaultBlockState());
        if (!model.isGui3d() || !hasQuads(model)) return null;
        if (item.hasFoil()) model = ClientPlatformHelper.get().createdFoiledModel(model);
        return new TransformedModel(model, blockTransform(side));
    }

    /**
     * Whether an item is drawn as a small block at a turtle's side: a block item whose model is a 3D one, with quads or
     * drawn by its own renderer.
     *
     * @param item The item.
     * @return Whether it is drawn as a block, otherwise flat.
     */
    public static boolean isSmallBlock(ItemStack item) {
        if (!(item.getItem() instanceof BlockItem)) return false;
        var model = Minecraft.getInstance().getItemRenderer().getItemModelShaper().getItemModel(item);
        return model.isGui3d() && (model.isCustomRenderer() || hasQuads(model));
    }

    /**
     * Where a small block sits at a turtle's side, as a transformation of the block's model space.
     *
     * @param side The side.
     * @return The transformation.
     */
    public static Transformation blockTransform(TurtleSide side) {
        return side == TurtleSide.LEFT ? LEFT_BLOCK : RIGHT_BLOCK;
    }

    private static boolean hasQuads(BakedModel model) {
        var random = RandomSource.create(42);
        if (!model.getQuads(null, null, random).isEmpty()) return true;
        for (var direction : Direction.values()) {
            if (!model.getQuads(null, direction, random).isEmpty()) return true;
        }
        return false;
    }

    @Override
    public TransformedModel getModel(TurtleEquipment upgrade, @Nullable ITurtleAccess turtle, TurtleSide side, DataComponentPatch data) {
        var model = sideModel(upgrade.getUpgradeItem(data), side);
        return model != null ? model : TurtleUpgradeModeller.<TurtleEquipment>flatItem().getModel(upgrade, turtle, side, data);
    }

    @Override
    public TransformedModel getModel(TurtleEquipment upgrade, UpgradeData<ITurtleUpgrade> data, TurtleSide side) {
        var model = sideModel(data.getUpgradeItem(), side);
        return model != null ? model : TurtleUpgradeModeller.<TurtleEquipment>flatItem().getModel(upgrade, data, side);
    }

    @Override
    public Stream<ResourceLocation> getDependencies() {
        return Stream.concat(
            TurtleEquipment.SHULKER_BOXES.stream().map(TurtleEquipmentModeller::shulkerModel),
            Stream.of(TANK_MODEL)
        ).flatMap(name -> Stream.of(model(name, TurtleSide.LEFT), model(name, TurtleSide.RIGHT)));
    }
}

// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.turtle;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Transformation;
import com.mojang.serialization.MapCodec;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.client.StandaloneModel;
import dev.averagewebdev.ccpolyglot.api.client.turtle.ItemUpgradeModel;
import dev.averagewebdev.ccpolyglot.api.client.turtle.TurtleUpgradeModel;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleEquipment;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.TrackingItemStackRenderState;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * The {@link TurtleUpgradeModel} of {@link TurtleEquipment}: a shulker box or our tank as a slab on the turtle's side,
 * another block item as a small copy of its model at the side, any other item flat, like a tool.
 */
public final class TurtleEquipmentModel implements TurtleUpgradeModel {
    public static final Identifier ID = Identifier.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "equipment");
    private static final TurtleUpgradeModel.Unbaked UNBAKED = new Unbaked();
    public static final MapCodec<TurtleUpgradeModel.Unbaked> CODEC = MapCodec.unit(UNBAKED);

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
    private static final BlockRenderer LEFT_BLOCK = new BlockRenderer(blockTransform(-3.5f / 16));
    private static final BlockRenderer RIGHT_BLOCK = new BlockRenderer(blockTransform(13.5f / 16));

    private static Transformation blockTransform(float x) {
        // Centred on the turtle's side like the slabs; half a pixel inside the turtle, so there is no gap.
        var matrix = new Matrix4f()
            .translate(x, (8.5f / 16) - BLOCK_SIZE / 2, (7.5f / 16) - BLOCK_SIZE / 2)
            .scale(BLOCK_SIZE);
        return new Transformation(matrix);
    }

    private static Identifier model(String name, TurtleSide side) {
        return Identifier.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, name + (side == TurtleSide.LEFT ? "_left" : "_right"));
    }

    /** The items drawn as a slab, with their model name. */
    private static Stream<Map.Entry<Item, String>> slabItems() {
        return Stream.concat(
            TurtleEquipment.SHULKER_BOXES.stream().map(item -> Map.entry(item, shulkerModel(item))),
            Stream.of(Map.entry(ModRegistry.Items.TANK.get(), TANK_MODEL))
        );
    }

    private final Map<Item, StandaloneModel> leftSlabs;
    private final Map<Item, StandaloneModel> rightSlabs;
    private final TurtleUpgradeModel flat;

    private TurtleEquipmentModel(Map<Item, StandaloneModel> leftSlabs, Map<Item, StandaloneModel> rightSlabs, TurtleUpgradeModel flat) {
        this.leftSlabs = leftSlabs;
        this.rightSlabs = rightSlabs;
        this.flat = flat;
    }

    /**
     * Get the unbaked {@link TurtleEquipmentModel}.
     *
     * @return The unbaked equipment model.
     */
    public static TurtleUpgradeModel.Unbaked unbaked() {
        return UNBAKED;
    }

    @Override
    public void renderForItem(UpgradeData<ITurtleUpgrade> upgrade, TurtleSide side, ItemStackRenderState renderer, ItemModelResolver resolver, ItemTransform transform, int seed) {
        var item = upgrade.getUpgradeItem();

        // A shulker box or our tank: a slab on the turtle's side.
        var slab = (side == TurtleSide.LEFT ? leftSlabs : rightSlabs).get(item.getItem());
        if (slab != null) {
            renderer.appendModelIdentityElement(this);
            renderer.appendModelIdentityElement(slab);
            renderer.appendModelIdentityElement(transform);

            var layer = renderer.newLayer();
            layer.setItemTransform(transform);
            slab.setupItemLayer(layer);
            return;
        }

        if (renderBlock(item, side, renderer, resolver, transform, seed)) return;
        flat.renderForItem(upgrade, side, renderer, resolver, transform, seed);
    }

    /** A block item's model, small at the turtle's side; {@code false} for an item drawn flat. */
    private boolean renderBlock(ItemStack item, TurtleSide side, ItemStackRenderState renderer, ItemModelResolver resolver, ItemTransform transform, int seed) {
        if (!(item.getItem() instanceof BlockItem)) return false;

        var childState = new TrackingItemStackRenderState();
        resolver.updateForTopItem(childState, item, ItemDisplayContext.NONE, null, null, seed);
        // A flat (not block-lit) or empty model is drawn like any other item. Items drawn by their own renderer (a
        // chest) are part of the item's render state now, so they need no fallback to the block's model.
        if (childState.isEmpty() || !childState.usesBlockLight()) return false;

        renderer.appendModelIdentityElement(this);
        renderer.appendModelIdentityElement(childState.getModelIdentity());
        renderer.appendModelIdentityElement(side);
        renderer.appendModelIdentityElement(transform);

        var layer = renderer.newLayer();
        layer.setItemTransform(transform);
        layer.setupSpecialModel(side == TurtleSide.LEFT ? LEFT_BLOCK : RIGHT_BLOCK, childState);
        return true;
    }

    private static final class Unbaked implements TurtleUpgradeModel.Unbaked {
        @Override
        public MapCodec<? extends TurtleUpgradeModel.Unbaked> type() {
            return CODEC;
        }

        @Override
        public TurtleUpgradeModel bake(ModelBaker baker) {
            Map<Item, StandaloneModel> left = new HashMap<>(), right = new HashMap<>();
            slabItems().forEach(entry -> {
                left.put(entry.getKey(), StandaloneModel.of(model(entry.getValue(), TurtleSide.LEFT), baker));
                right.put(entry.getKey(), StandaloneModel.of(model(entry.getValue(), TurtleSide.RIGHT), baker));
            });
            return new TurtleEquipmentModel(Map.copyOf(left), Map.copyOf(right), ItemUpgradeModel.unbaked().bake(baker));
        }

        @Override
        public void resolveDependencies(Resolver resolver) {
            slabItems().forEach(entry -> {
                resolver.markDependency(model(entry.getValue(), TurtleSide.LEFT));
                resolver.markDependency(model(entry.getValue(), TurtleSide.RIGHT));
            });
        }
    }

    private record BlockRenderer(Transformation transform) implements SpecialModelRenderer<ItemStackRenderState> {
        @Override
        public void submit(
            @Nullable ItemStackRenderState state, PoseStack poseStack, SubmitNodeCollector sink,
            int light, int overlay, boolean foil, int outlineColour
        ) {
            if (state == null) return;
            poseStack.pushPose();
            poseStack.mulPose(transform.getMatrix());
            state.submit(poseStack, sink, light, overlay, outlineColour);
            poseStack.popPose();
        }

        @Override
        public void getExtents(Consumer<Vector3fc> set) {
        }

        @Override
        public @Nullable ItemStackRenderState extractArgument(ItemStack itemStack) {
            return null;
        }
    }
}

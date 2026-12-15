// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.client.model.turtle;

import com.google.common.cache.CacheBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Transformation;
import dev.averagewebdev.ccpolyglot.api.client.TransformedModel;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.client.platform.ClientPlatformHelper;
import dev.averagewebdev.ccpolyglot.client.turtle.HandModels;
import dev.averagewebdev.ccpolyglot.client.turtle.ModuleIcons;
import dev.averagewebdev.ccpolyglot.client.turtle.look.TurtleLook;
import dev.averagewebdev.ccpolyglot.client.turtle.look.TurtleLooks;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleOverlay;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleModules;
import dev.averagewebdev.ccpolyglot.shared.turtle.items.TurtleItem;
import dev.averagewebdev.ccpolyglot.shared.turtle.modules.TurtleModuleContents;
import dev.averagewebdev.ccpolyglot.shared.util.DataComponentUtil;
import dev.averagewebdev.ccpolyglot.shared.util.Holiday;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/**
 * Combines several individual models together to form a turtle.
 *
 * @param <T> The type of the resulting "baked model".
 */
public final class TurtleModelParts<T> {
    private static final Transformation identity, flip;

    static {
        var stack = new PoseStack();
        stack.translate(0.5f, 0.5f, 0.5f);
        stack.scale(1, -1, 1);
        stack.translate(-0.5f, -0.5f, -0.5f);

        identity = Transformation.identity();
        flip = new Transformation(stack.last().pose());
    }

    private record Combination(
        boolean colour,
        HandItem leftHand,
        HandItem rightHand,
        int moduleSlots,
        List<HandItem> modules,
        HandItem back,
        @Nullable TurtleOverlay overlay,
        boolean christmas,
        boolean flip
    ) {
    }

    /** An item (in a hand, a module) as a cache key: items compare by their item and components, not by identity. */
    private record HandItem(ItemStack stack) {
        @Override
        public boolean equals(Object o) {
            return o instanceof HandItem other && ItemStack.isSameItemSameComponents(stack, other.stack);
        }

        @Override
        public int hashCode() {
            return ItemStack.hashItemAndComponents(stack);
        }
    }

    private final BakedModel familyModel;
    private final BakedModel colourModel;
    private final Function<TransformedModel, BakedModel> transformer;
    private final Function<Combination, T> buildModel;

    /**
     * A cache of {@link TransformedModel} to the transformed {@link BakedModel}. This helps us pool the transformed
     * instances, reducing memory usage and hopefully ensuring their caches are hit more often!
     */
    private final Map<TransformedModel, BakedModel> transformCache = CacheBuilder.newBuilder()
        .concurrencyLevel(1)
        .expireAfterAccess(30, TimeUnit.SECONDS)
        .<TransformedModel, BakedModel>build()
        .asMap();

    /**
     * A cache of {@link Combination}s to the combined model.
     */
    private final Map<Combination, T> modelCache = CacheBuilder.newBuilder()
        .concurrencyLevel(1)
        .expireAfterAccess(30, TimeUnit.SECONDS)
        .<Combination, T>build()
        .asMap();

    public TurtleModelParts(BakedModel familyModel, BakedModel colourModel, ModelTransformer transformer, Function<List<BakedModel>, T> combineModel) {
        this.familyModel = familyModel;
        this.colourModel = colourModel;
        this.transformer = x -> transformer.transform(x.model(), x.matrix());
        buildModel = x -> combineModel.apply(buildModel(x));
    }

    public T getModel(ItemStack stack) {
        var combination = getCombination(stack);
        return modelCache.computeIfAbsent(combination, buildModel);
    }

    private Combination getCombination(ItemStack stack) {
        var christmas = Holiday.getCurrent() == Holiday.CHRISTMAS;
        var leftHand = new HandItem(TurtleItem.getHand(stack, TurtleSide.LEFT));
        var rightHand = new HandItem(TurtleItem.getHand(stack, TurtleSide.RIGHT));
        var overlay = TurtleItem.getOverlay(stack);
        var label = DataComponentUtil.getCustomName(stack);
        var flip = label != null && (label.equals("Dinnerbone") || label.equals("Grumm"));

        var moduleSlots = moduleSlots(stack);
        var modules = new ArrayList<HandItem>(moduleSlots);
        for (var slot = 0; slot < Math.min(moduleSlots, ModuleIcons.MAX_DRAWN); slot++) {
            var module = TurtleItem.getModule(stack, slot);
            modules.add(new HandItem(module == null ? ItemStack.EMPTY : module.getUpgradeItem()));
        }

        var backSlot = TurtleModules.backSlot(stack.getOrDefault(ModRegistry.DataComponents.TURTLE_MODULES.get(), TurtleModuleContents.EMPTY));
        var backModule = backSlot < 0 ? null : TurtleItem.getModule(stack, backSlot);
        var back = new HandItem(backModule == null ? ItemStack.EMPTY : backModule.getUpgradeItem());

        return new Combination(stack.has(DataComponents.DYED_COLOR), leftHand, rightHand, moduleSlots, modules, back, overlay, christmas, flip);
    }

    /** The module slots of a turtle item: its upgrades' as far as the client knows them, at least the ones in use. */
    private static int moduleSlots(ItemStack stack) {
        var used = 0;
        for (var entry : stack.getOrDefault(ModRegistry.DataComponents.TURTLE_MODULES.get(), TurtleModuleContents.EMPTY).modules()) {
            used = Math.max(used, entry.slot() + 1);
        }
        if (!(stack.getItem() instanceof TurtleItem item)) return used;
        var level = Minecraft.getInstance().level;
        var attributes = item.getAttributes(stack, level == null ? null : level.registryAccess());
        return Math.max(used, attributes.getInt(ModRegistry.CarrierAttributes.MODULE_SLOTS.get()));
    }

    private List<BakedModel> buildModel(Combination combo) {
        var mc = Minecraft.getInstance();
        var modelManager = mc.getItemRenderer().getItemModelShaper().getModelManager();

        var transformation = combo.flip ? flip : identity;
        var parts = new ArrayList<BakedModel>(4);
        var body = combo.modules().stream().map(HandItem::stack).filter(x -> !x.isEmpty() && TurtleLooks.of(x).body().isPresent()).findFirst();
        if (body.isPresent()) {
            addBody(parts, modelManager, transformation, body.get());
        } else {
            parts.add(transform(combo.colour() ? colourModel : familyModel, transformation));

            if (combo.overlay() != null) addPart(parts, modelManager, transformation, combo.overlay().model());

            var showChristmas = TurtleOverlay.showElfOverlay(combo.overlay(), combo.christmas());
            if (showChristmas) addPart(parts, modelManager, transformation, TurtleOverlay.ELF_MODEL);
        }

        addHand(parts, transformation, TurtleSide.LEFT, combo.leftHand().stack());
        addHand(parts, transformation, TurtleSide.RIGHT, combo.rightHand().stack());

        addModules(parts, modelManager, transformation, combo);
        addBack(parts, modelManager, transformation, combo.back().stack());

        return parts;
    }

    /**
     * A module with a body look instead of the turtle's body, as the placed turtle draws it; an item drawn by its own
     * renderer leaves the inside empty.
     */
    private void addBody(List<BakedModel> parts, ModelManager modelManager, Transformation transformation, ItemStack item) {
        var body = TurtleLooks.of(item).body().orElseThrow();
        parts.add(transform(ClientPlatformHelper.get().getModel(modelManager, body.model()), transformation));
        if (body.inner() != TurtleLook.Inner.ITEM) return;

        var model = Minecraft.getInstance().getItemRenderer().getItemModelShaper().getItemModel(item);
        if (model.isCustomRenderer()) return;
        var matrix = ModuleIcons.bodyTransform().translate(0.5f, 0.5f, 0.5f).mul(ModuleIcons.displayTransform(model.getTransforms().getTransform(ItemDisplayContext.NONE)));
        parts.add(transform(model, transformation.compose(new Transformation(matrix))));
    }

    /** The module worn on the back, as the placed turtle draws it; an item drawn by its own renderer is left out. */
    private void addBack(List<BakedModel> parts, ModelManager modelManager, Transformation transformation, ItemStack item) {
        if (item.isEmpty()) return;
        var look = TurtleLooks.of(item).back();
        if (look.isPresent()) {
            parts.add(transform(ClientPlatformHelper.get().getModel(modelManager, look.get()), transformation));
            return;
        }

        var model = Minecraft.getInstance().getItemRenderer().getItemModelShaper().getItemModel(item);
        if (model.isCustomRenderer()) return;
        var matrix = ModuleIcons.backTransform().mul(ModuleIcons.displayTransform(model.getTransforms().fixed));
        parts.add(transform(model, transformation.compose(new Transformation(matrix))));
    }

    /** The module slots as buttons on the head with their modules' icons, as the placed turtle draws them. */
    private void addModules(List<BakedModel> parts, ModelManager modelManager, Transformation transformation, Combination combo) {
        var cells = ModuleIcons.layout(combo.moduleSlots());
        if (cells.isEmpty()) return;

        var button = ClientPlatformHelper.get().getModel(modelManager, ModuleIcons.BUTTON_MODEL);
        var itemModels = Minecraft.getInstance().getItemRenderer().getItemModelShaper();
        for (var cell : cells) {
            parts.add(transform(button, transformation.compose(new Transformation(cell.buttonTransform()))));

            var item = combo.modules().get(cell.slot()).stack();
            if (item.isEmpty()) continue;
            var model = itemModels.getItemModel(item);
            // An item drawn by its own renderer has nothing to bake (#97 P6 Q10).
            if (model.isCustomRenderer()) continue;
            var icon = cell.iconTransform().mul(ModuleIcons.displayTransform(model.getTransforms().gui));
            parts.add(transform(model, transformation.compose(new Transformation(icon))));
        }
    }

    private void addPart(List<BakedModel> parts, ModelManager modelManager, Transformation transformation, ResourceLocation model) {
        parts.add(transform(ClientPlatformHelper.get().getModel(modelManager, model), transformation));
    }

    private void addHand(List<BakedModel> parts, Transformation transformation, TurtleSide side, ItemStack item) {
        if (item.isEmpty()) return;
        var model = HandModels.model(item, side);
        parts.add(transform(model.model(), transformation.compose(model.matrix())));
    }

    private BakedModel transform(BakedModel model, Transformation transformation) {
        if (transformation.equals(Transformation.identity())) return model;
        return transformCache.computeIfAbsent(new TransformedModel(model, transformation), transformer);
    }

    public interface ModelTransformer {
        BakedModel transform(BakedModel model, Transformation transformation);
    }
}

// SPDX-FileCopyrightText: 2023 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.model;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.client.model.turtle.UnbakedTurtleModel;
import dev.averagewebdev.ccpolyglot.client.turtle.look.TurtleLooks;
import dev.averagewebdev.ccpolyglot.mixin.client.BlockModelAccessor;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.fabricmc.fabric.api.client.model.loading.v1.PreparableModelLoadingPlugin;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * Provides custom model loading for various CC models.
 * <p>
 * This is used from a {@link PreparableModelLoadingPlugin}, which {@linkplain #prepare(ResourceManager, Executor) loads
 * data from disk} in parallel with other loader plugins, and then hooks into the model loading pipeline
 * ({@link #loadModel(ResourceLocation)}, {@link #wrapModel(ModelModifier.AfterBake.Context, BakedModel)}).
 *
 * @see EmissiveBakedModel
 * @see UnbakedTurtleModel
 */
public final class CustomModelLoader {
    private static final Logger LOG = LoggerFactory.getLogger(CustomModelLoader.class);
    private static final FileToIdConverter converter = FileToIdConverter.json("models");

    private final Map<ResourceLocation, UnbakedModel> models = new HashMap<>();
    private final Map<ResourceLocation, String> emissiveModels = new HashMap<>();
    private final Collection<ResourceLocation> extraModels;
    private final TurtleLooks turtleLooks;

    private CustomModelLoader(Collection<ResourceLocation> extraModels, TurtleLooks turtleLooks) {
        this.extraModels = extraModels;
        this.turtleLooks = turtleLooks;
    }

    public static CompletableFuture<CustomModelLoader> prepare(ResourceManager resources, Executor executor) {
        return CompletableFuture.supplyAsync(() -> {
            var loader = new CustomModelLoader(ExtraModels.loadAll(resources), TurtleLooks.load(resources));
            for (var resource : resources.listResources("models", x -> x.getNamespace().equals(CCPolyglotAPI.MOD_ID) && x.getPath().endsWith(".json")).entrySet()) {
                loader.loadModel(resource.getKey(), resource.getValue());
            }
            return loader;
        }, executor);
    }

    private void loadModel(ResourceLocation path, Resource resource) {
        var id = converter.fileToId(path);

        try {
            JsonObject model;
            try (Reader reader = resource.openAsReader()) {
                model = GsonHelper.parse(reader).getAsJsonObject();
            }

            var loader = GsonHelper.getAsString(model, "loader", null);
            if (loader != null) {
                var unbaked = switch (loader) {
                    case CCPolyglotAPI.MOD_ID + ":turtle" -> UnbakedTurtleModel.parse(model);
                    default -> throw new JsonParseException("Unknown model loader " + loader);
                };
                models.put(id, unbaked);
            }

            var emissive = GsonHelper.getAsString(model, "cc_polyglot:emissive_texture", null);
            if (emissive != null) emissiveModels.put(id, emissive);
        } catch (IllegalArgumentException | IOException | JsonParseException e) {
            LOG.error("Couldn't parse model file {} from {}", id, path, e);
        }
    }

    public Collection<ResourceLocation> getExtraModels() {
        return extraModels;
    }

    public TurtleLooks getTurtleLooks() {
        return turtleLooks;
    }

    /**
     * Load a custom model. This searches for CC models with a custom {@code loader} field.
     *
     * @param path The path of the model to load.
     * @return The unbaked model that has been loaded, or {@code null} if the model should be loaded as a vanilla model.
     */
    public @Nullable UnbakedModel loadModel(ResourceLocation path) {
        return path.getNamespace().equals(CCPolyglotAPI.MOD_ID) ? models.get(path) : null;
    }

    /**
     * Wrap a baked model.
     * <p>
     * This just finds models which specify an emissive texture ({@code cc_polyglot:emissive_texture} in the JSON) and
     * wraps them in a {@link EmissiveBakedModel}.
     *
     * @param ctx   The current model loading context.
     * @param baked The baked model to wrap.
     * @return The wrapped model.
     */
    public BakedModel wrapModel(ModelModifier.AfterBake.Context ctx, BakedModel baked) {
        var id = ctx.resourceId();
        if (id == null || !id.getNamespace().equals(CCPolyglotAPI.MOD_ID)) return baked;
        if (!(ctx.sourceModel() instanceof BlockModel model)) return baked;

        var emissive = getEmissive(id, model);
        return emissive == null ? baked : EmissiveBakedModel.wrap(baked, ctx.textureGetter().apply(model.getMaterial(emissive)));
    }

    private @Nullable String getEmissive(ResourceLocation id, BlockModel model) {
        while (true) {
            var emissive = emissiveModels.get(id);
            if (emissive != null) return emissive;

            id = ((BlockModelAccessor) model).cc_polyglot$getParentLocation();
            model = ((BlockModelAccessor) model).cc_polyglot$getParent();

            if (id == null || model == null) return null;
        }
    }
}

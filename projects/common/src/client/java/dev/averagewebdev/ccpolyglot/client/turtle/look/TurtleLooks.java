// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.turtle.look;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;

/**
 * The {@link TurtleLook}s of the current resource packs, by item id.
 * <p>
 * The looks are read while the models are loaded (they name models that must be baked with the others), so a changed
 * look takes effect with the next resource reload.
 */
public final class TurtleLooks {
    private static final Logger LOG = LoggerFactory.getLogger(TurtleLooks.class);

    /** The directory of the look files: {@code assets/cc_polyglot/turtle_looks/<namespace>/<path>.json}. */
    public static final String DIRECTORY = "turtle_looks";

    private static final FileToIdConverter FILES = FileToIdConverter.json(DIRECTORY);

    private static volatile TurtleLooks current = new TurtleLooks(Map.of());

    private final Map<ResourceLocation, TurtleLook> looks;

    private TurtleLooks(Map<ResourceLocation, TurtleLook> looks) {
        this.looks = Map.copyOf(looks);
    }

    /**
     * Read the looks of the given resources.
     *
     * @param resources The resource manager.
     * @return The looks.
     */
    public static TurtleLooks load(ResourceManager resources) {
        return fromResources(FILES.listMatchingResources(resources));
    }

    static TurtleLooks fromResources(Map<ResourceLocation, Resource> files) {
        Map<ResourceLocation, TurtleLook> looks = new HashMap<>();
        for (var entry : files.entrySet()) {
            var file = entry.getKey();
            var item = itemId(file);
            if (item == null) {
                LOG.error("Turtle look {} is not named <namespace>/<path> after its item", file);
                continue;
            }

            try (var reader = entry.getValue().openAsReader()) {
                JsonElement json = JsonParser.parseReader(reader);
                looks.put(item, TurtleLook.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow(JsonParseException::new));
            } catch (IOException | RuntimeException e) {
                LOG.error("Failed to load turtle look {}", file, e);
            }
        }
        return new TurtleLooks(looks);
    }

    /**
     * The item a look file is for: {@code cc_polyglot:turtle_looks/minecraft/chest.json} is {@code minecraft:chest}.
     *
     * @param file The file's location.
     * @return The item id, or {@code null} for a file outside our namespace or without an item namespace.
     */
    static @Nullable ResourceLocation itemId(ResourceLocation file) {
        if (!file.getNamespace().equals(CCPolyglotAPI.MOD_ID)) return null;
        var name = FILES.fileToId(file).getPath();
        var slash = name.indexOf('/');
        if (slash <= 0 || slash == name.length() - 1) return null;
        return ResourceLocation.tryBuild(name.substring(0, slash), name.substring(slash + 1));
    }

    /**
     * Use these looks from now on.
     *
     * @param looks The looks of the resources just loaded.
     */
    public static void install(TurtleLooks looks) {
        current = looks;
    }

    /**
     * The look of an item.
     *
     * @param stack The item.
     * @return Its look, {@link TurtleLook#NONE} if it has none.
     */
    public static TurtleLook of(ItemStack stack) {
        return current.get(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    /**
     * The look of an item id.
     *
     * @param item The item id.
     * @return Its look, {@link TurtleLook#NONE} if it has none.
     */
    public TurtleLook get(ResourceLocation item) {
        return looks.getOrDefault(item, TurtleLook.NONE);
    }

    /**
     * The models these looks name.
     *
     * @return The model ids.
     */
    public Stream<ResourceLocation> models() {
        return looks.values().stream().flatMap(TurtleLook::models);
    }
}

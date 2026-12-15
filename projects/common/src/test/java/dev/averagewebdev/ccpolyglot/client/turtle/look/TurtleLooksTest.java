// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.turtle.look;

import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class TurtleLooksTest {
    private static ResourceLocation file(String path) {
        return ResourceLocation.fromNamespaceAndPath("cc_polyglot", "turtle_looks/" + path + ".json");
    }

    @SuppressWarnings("DataFlowIssue")
    private static Resource json(String json) {
        return new Resource(null, () -> new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
    }

    private static ResourceLocation id(String id) {
        return ResourceLocation.parse(id);
    }

    @Test
    void fileNamesTheItem() {
        assertEquals(id("minecraft:white_shulker_box"), TurtleLooks.itemId(file("minecraft/white_shulker_box")));
        assertEquals(id("mekanism:block/energy_cube"), TurtleLooks.itemId(file("mekanism/block/energy_cube")));
    }

    @Test
    void fileWithoutAnItemNamespace() {
        assertNull(TurtleLooks.itemId(file("chest")));
        assertNull(TurtleLooks.itemId(file("minecraft/")));
        assertNull(TurtleLooks.itemId(ResourceLocation.fromNamespaceAndPath("other", "turtle_looks/minecraft/chest.json")));
    }

    @Test
    void readsEveryPart() {
        var looks = TurtleLooks.fromResources(Map.of(file("mymod/cube"), json("""
            {
              "hand": { "left": "mymod:block/cube_left", "right": "mymod:block/cube_right" },
              "back": "mymod:block/cube_back",
              "body": { "model": "mymod:block/cube_frames" }
            }
            """)));

        var look = looks.get(id("mymod:cube"));
        assertEquals(id("mymod:block/cube_left"), look.hand().orElseThrow().model(TurtleSide.LEFT));
        assertEquals(id("mymod:block/cube_right"), look.hand().orElseThrow().model(TurtleSide.RIGHT));
        assertEquals(id("mymod:block/cube_back"), look.back().orElseThrow());
        assertEquals(TurtleLook.Inner.ITEM, look.body().orElseThrow().inner(), "The item is drawn inside by default");
        assertEquals(
            List.of(id("mymod:block/cube_left"), id("mymod:block/cube_right"), id("mymod:block/cube_back"), id("mymod:block/cube_frames")),
            looks.models().toList()
        );
    }

    @Test
    void everyPartIsOptional() {
        var looks = TurtleLooks.fromResources(Map.of(file("mymod/plain"), json("{}")));
        assertEquals(TurtleLook.NONE, looks.get(id("mymod:plain")));
    }

    @Test
    void anItemWithoutAFileHasNoLook() {
        assertEquals(TurtleLook.NONE, TurtleLooks.fromResources(Map.of()).get(id("minecraft:chest")));
    }

    @Test
    void aBrokenFileIsSkipped() {
        var files = new LinkedHashMap<ResourceLocation, Resource>();
        files.put(file("mymod/broken"), json("{ \"back\": 42 }"));
        files.put(file("mymod/not_json"), json("{"));
        files.put(file("mymod/good"), json("{ \"back\": \"mymod:block/good_back\" }"));
        var looks = TurtleLooks.fromResources(files);

        assertEquals(TurtleLook.NONE, looks.get(id("mymod:broken")));
        assertEquals(TurtleLook.NONE, looks.get(id("mymod:not_json")));
        assertEquals(id("mymod:block/good_back"), looks.get(id("mymod:good")).back().orElseThrow());
    }

    @Test
    void innerNone() {
        var looks = TurtleLooks.fromResources(Map.of(file("mymod/frame"), json("""
            { "body": { "model": "mymod:block/frame", "inner": "none" } }
            """)));
        assertEquals(TurtleLook.Inner.NONE, looks.get(id("mymod:frame")).body().orElseThrow().inner());
    }
}

// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.details;

import dev.averagewebdev.ccpolyglot.api.detail.BlockReference;
import dev.averagewebdev.ccpolyglot.api.detail.Detail;
import dev.averagewebdev.ccpolyglot.api.detail.VanillaDetailRegistries;
import dev.averagewebdev.ccpolyglot.api.scripting.OpenFields;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptObject;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.properties.Property;
import org.jspecify.annotations.Nullable;

import java.util.Map;
<<<<<<< HEAD
import java.util.Set;

public class BlockDetails {
    /**
     * Information about a block in the world ({@code turtle.inspect()}, {@code commands.getBlockInfo()}).
     *
     * @param name      The block id, e.g. {@code "minecraft:oak_log"}.
     * @param state     The block state's properties, e.g. {@code { axis: "x" }}: strings, numbers or booleans.
     * @param tags      Every tag id the block has; only in the full details.
     * @param mapColor  The block's map colour, if it has one; only in the full details.
     * @param mapColour The same as {@code mapColor}.
     * @cc.open Other mods' detail providers add their own fields; {@code state} holds the properties the block
     * declares.
     * @cc-r.interface
     */
    @OpenFields
    public record BlockDetail(
        String name, ScriptObject<String, Object> state, @Nullable Set<String> tags, @Nullable Integer mapColor,
        @Nullable Integer mapColour
    ) {
    }

    /** The full details of a block, through the registry (other mods' fields included). */
    @SuppressWarnings("unchecked")
    public static Detail<BlockDetail> details(BlockReference block) {
        return (Detail<BlockDetail>) VanillaDetailRegistries.BLOCK_IN_WORLD.getDetails(block);
    }

    public static BlockDetail basic(BlockReference block) {
        return new BlockDetail(name(block), state(block), null, null, null);
    }

    public static BlockDetail full(BlockReference block) {
        var mapColour = DetailHelpers.getMapColour(block.level(), block.pos(), block.state());
        return new BlockDetail(name(block), state(block), DetailHelpers.getTags(block.state().getTags()), mapColour, mapColour);
    }

    private static String name(BlockReference block) {
        return DetailHelpers.getId(BuiltInRegistries.BLOCK, block.state().getBlock());
    }

    private static ScriptObject<String, Object> state(BlockReference block) {
        var state = block.state();
        var table = new ScriptObject<String, Object>();
        for (Map.Entry<Property<?>, ? extends Comparable<?>> entry : state.getValues().entrySet()) {
            var property = entry.getKey();
            table.put(property.getName(), getPropertyValue(property, entry.getValue()));
        }
        return table;
=======
import java.util.stream.Collectors;

public class BlockDetails {
    public static void fillBasic(Map<? super String, Object> data, BlockReference block) {
        var state = block.state();

        data.put("name", DetailHelpers.getId(BuiltInRegistries.BLOCK, state.getBlock()));

        data.put("state", state.getValues().collect(Collectors.toMap(
            x -> x.property().getName(),
            x -> getPropertyValue(x.property(), x.value())
        )));
    }

    public static void fill(Map<? super String, Object> data, BlockReference block) {
        data.put("tags", DetailHelpers.getTags(block.state()));
        DetailHelpers.fillMapColour(data, block.level(), block.pos(), block.state());
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static Object getPropertyValue(Property property, Comparable value) {
        if (value instanceof String || value instanceof Number || value instanceof Boolean) return value;
        return property.getName(value);
    }
}

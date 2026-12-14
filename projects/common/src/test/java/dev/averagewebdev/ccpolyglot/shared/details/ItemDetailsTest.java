// SPDX-FileCopyrightText: 2025 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.details;

import dev.averagewebdev.ccpolyglot.api.detail.Detail;
import dev.averagewebdev.ccpolyglot.api.detail.VanillaDetailRegistries;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.test.core.CustomMatchers;
import dev.averagewebdev.ccpolyglot.test.shared.WithMinecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import org.hamcrest.Matcher;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;

@WithMinecraft
class ItemDetailsTest {
    /**
     * Test that all potion-imbued items (potions, throwables and arrows) have the correct duration.
     */
    @Test
    public void testPotionDurations() {
        assertThat(
            details(PotionContents.createItemStack(Items.POTION, Potions.LONG_NIGHT_VISION)),
            containsEntryWith("potionEffects", contains(allOf(containsEntry("name", "minecraft:night_vision"), containsEntry("duration", 480L))))
        );

        assertThat(
            details(PotionContents.createItemStack(Items.LINGERING_POTION, Potions.LONG_NIGHT_VISION)),
            containsEntryWith("potionEffects", contains(allOf(containsEntry("name", "minecraft:night_vision"), containsEntry("duration", 120L))))
        );

        assertThat(
            details(PotionContents.createItemStack(Items.SPLASH_POTION, Potions.LONG_NIGHT_VISION)),
            containsEntryWith("potionEffects", contains(allOf(containsEntry("name", "minecraft:night_vision"), containsEntry("duration", 480L))))
        );

        assertThat(
            details(PotionContents.createItemStack(Items.TIPPED_ARROW, Potions.LONG_NIGHT_VISION)),
            containsEntryWith("potionEffects", contains(allOf(containsEntry("name", "minecraft:night_vision"), containsEntry("duration", 60L))))
        );
    }

    /**
     * A sword's attack damage and speed are its attributes; the component count includes its kind's defaults.
     */
    @Test
    public void testAttributesAndComponentCount() {
        var details = details(new ItemStack(Items.DIAMOND_SWORD));
        assertThat(details, containsEntryWith("attributes", hasItem(allOf(
            containsEntry("attribute", "minecraft:generic.attack_damage"),
            containsEntry("amount", 6L),
            containsEntry("operation", "add_value"),
            containsEntry("slot", "mainhand")
        ))));
        assertThat(details, containsEntry("componentCount", (long) new ItemStack(Items.DIAMOND_SWORD).getComponents().size()));
        assertThat(details(new ItemStack(Items.DIRT)), not(hasKey("attributes")));
    }

    /**
     * An item that places a block names it, whether or not the block has its own item id; the plain details (read on
     * the computer thread) have it too.
     */
    @Test
    public void testBlock() {
        assertThat(plainDetails(new ItemStack(Items.REDSTONE)), containsEntryWith("block", allOf(
            containsEntry("name", "minecraft:redstone_wire"), containsEntry("falls", false)
        )));
        assertThat(plainDetails(new ItemStack(Items.GLASS)), containsEntryWith("block", allOf(
            containsEntry("name", "minecraft:glass"), containsEntry("falls", false)
        )));
        assertThat(plainDetails(new ItemStack(Items.SAND)), containsEntryWith("block", containsEntry("falls", true)));
        assertThat(plainDetails(new ItemStack(Items.GRAVEL)), containsEntryWith("block", containsEntry("falls", true)));
        assertThat(plainDetails(new ItemStack(Items.RED_CONCRETE_POWDER)), containsEntryWith("block", containsEntry("falls", true)));
        assertThat(details(new ItemStack(Items.SAND)), containsEntryWith("block", containsEntry("name", "minecraft:sand")));

        assertThat(plainDetails(new ItemStack(Items.DIAMOND_PICKAXE)), not(hasKey("block")));
        assertThat(plainDetails(new ItemStack(Items.WATER_BUCKET)), not(hasKey("block")));
    }

    /** The details as a script sees them, as plain Java maps and lists. */
    @SuppressWarnings("unchecked")
    private static Map<String, ?> details(ItemStack stack) {
        try {
            return (Map<String, ?>) ScriptValue.from(VanillaDetailRegistries.ITEM_STACK.getDetails(stack)).toJava();
        } catch (ScriptException e) {
            throw new AssertionError(e);
        }
    }

    /** The plain details ({@code turtle.getItemDetail} without {@code detailed}) as a script sees them. */
    @SuppressWarnings("unchecked")
    private static Map<String, ?> plainDetails(ItemStack stack) {
        try {
            return (Map<String, ?>) ScriptValue.from(new Detail<>(ItemDetails.of(stack, false))).toJava();
        } catch (ScriptException e) {
            throw new AssertionError(e);
        }
    }

    private static Matcher<Map<? extends String, ?>> containsEntry(String key, Object value) {
        return CustomMatchers.containsEntry(key, value);
    }

    @SuppressWarnings("unchecked")
    private static Matcher<Map<? extends String, ?>> containsEntryWith(String key, Matcher<?> value) {
        return CustomMatchers.containsEntryWith(key, (Matcher<? super Object>) value);
    }
}

// SPDX-FileCopyrightText: 2025 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.details;

import dev.averagewebdev.ccpolyglot.api.detail.VanillaDetailRegistries;
import dev.averagewebdev.ccpolyglot.test.core.CustomMatchers;
import dev.averagewebdev.ccpolyglot.test.shared.WithMinecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import org.hamcrest.Matcher;
import org.junit.jupiter.api.BeforeAll;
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
    @BeforeAll
    public static void setup() {
        VanillaDetailRegistries.ITEM_STACK.addProvider(ItemDetails::fill);
    }

    /**
     * Test that all potion-imbued items (potions, throwables and arrows) have the correct duration.
     */
    @Test
    public void testPotionDurations() {
        assertThat(
            VanillaDetailRegistries.ITEM_STACK.getDetails(PotionContents.createItemStack(Items.POTION, Potions.LONG_NIGHT_VISION)),
            containsEntryWith("potionEffects", contains(allOf(containsEntry("name", "minecraft:night_vision"), containsEntry("duration", 480.0))))
        );

        assertThat(
            VanillaDetailRegistries.ITEM_STACK.getDetails(PotionContents.createItemStack(Items.LINGERING_POTION, Potions.LONG_NIGHT_VISION)),
            containsEntryWith("potionEffects", contains(allOf(containsEntry("name", "minecraft:night_vision"), containsEntry("duration", 120.0))))
        );

        assertThat(
            VanillaDetailRegistries.ITEM_STACK.getDetails(PotionContents.createItemStack(Items.SPLASH_POTION, Potions.LONG_NIGHT_VISION)),
            containsEntryWith("potionEffects", contains(allOf(containsEntry("name", "minecraft:night_vision"), containsEntry("duration", 480.0))))
        );

        assertThat(
            VanillaDetailRegistries.ITEM_STACK.getDetails(PotionContents.createItemStack(Items.TIPPED_ARROW, Potions.LONG_NIGHT_VISION)),
            containsEntryWith("potionEffects", contains(allOf(containsEntry("name", "minecraft:night_vision"), containsEntry("duration", 60.0))))
        );
    }

    /**
     * A sword's attack damage and speed are its attributes; the component count includes its kind's defaults.
     */
    @Test
    public void testAttributesAndComponentCount() {
        var details = VanillaDetailRegistries.ITEM_STACK.getDetails(new ItemStack(Items.DIAMOND_SWORD));
        assertThat(details, containsEntryWith("attributes", hasItem(allOf(
            containsEntry("attribute", "minecraft:generic.attack_damage"),
            containsEntry("amount", 6.0),
            containsEntry("operation", "add_value"),
            containsEntry("slot", "mainhand")
        ))));
        assertThat(details, containsEntry("componentCount", new ItemStack(Items.DIAMOND_SWORD).getComponents().size()));
        assertThat(VanillaDetailRegistries.ITEM_STACK.getDetails(new ItemStack(Items.DIRT)), not(hasKey("attributes")));
    }

    private static Matcher<Map<? extends String, ?>> containsEntry(String key, Object value) {
        return CustomMatchers.containsEntry(key, value);
    }

    @SuppressWarnings("unchecked")
    private static Matcher<Map<? extends String, ?>> containsEntryWith(String key, Matcher<?> value) {
        return CustomMatchers.containsEntryWith(key, (Matcher<? super Object>) value);
    }
}

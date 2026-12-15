// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.hands;

import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/**
 * What a turtle is called after its hands: "Mining Turtle" for a pickaxe, "Handy Turtle" for hands with no tool.
 */
public final class HandNames {
    /** The adjective of a turtle with hands that hold no tool. */
    public static final String HANDY = "upgrade.cc_polyglot.mechanical_hand.adjective";
    public static final String MINING = "hand.cc_polyglot.mining.adjective";
    public static final String FELLING = "hand.cc_polyglot.felling.adjective";
    public static final String DIGGING = "hand.cc_polyglot.digging.adjective";
    public static final String FARMING = "hand.cc_polyglot.farming.adjective";
    public static final String MELEE = "hand.cc_polyglot.melee.adjective";
    public static final String SHEARING = "hand.cc_polyglot.shearing.adjective";

    private HandNames() {
    }

    /**
     * The adjective of a turtle: after the left hand's tool, else the right's, else "Handy".
     *
     * @param left  The left hand's item.
     * @param right The right hand's item.
     * @return The adjective.
     */
    public static Component adjective(ItemStack left, ItemStack right) {
        var key = toolAdjective(left);
        if (key == null) key = toolAdjective(right);
        return Component.translatable(key == null ? HANDY : key);
    }

    private static @Nullable String toolAdjective(ItemStack stack) {
        if (stack.is(ItemTags.PICKAXES)) return MINING;
        if (stack.is(ItemTags.AXES)) return FELLING;
        if (stack.is(ItemTags.SHOVELS)) return DIGGING;
        if (stack.is(ItemTags.HOES)) return FARMING;
        if (stack.is(ItemTags.SWORDS)) return MELEE;
        if (stack.is(Items.SHEARS)) return SHEARING;
        return null;
    }
}

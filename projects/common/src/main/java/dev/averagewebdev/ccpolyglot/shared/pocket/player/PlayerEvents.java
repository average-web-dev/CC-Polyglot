// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.player;

import dev.averagewebdev.ccpolyglot.api.scripting.Event;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Index;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.OneOf;
import dev.averagewebdev.ccpolyglot.shared.pocket.apis.PlayerAPI;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * The events a pocket computer with the player upgrade gets about the player carrying it (#104 P6). None come under
 * {@code pocket.player_access = off}, and never about another player.
 */
public final class PlayerEvents {
    static final String MAIN = "main";
    static final String OFF = "off";
    static final String ADDED = "added";
    static final String REMOVED = "removed";
    static final String CHANGED = "changed";

    private PlayerEvents() {
    }

    /**
     * The player right-clicked: a block, an entity, or the air with the item in their hand.
     *
     * @param hand     The hand: {@code "main"} or {@code "off"}.
     * @param slot     The slot of that hand.
     * @param item     The item in the hand, or {@code null} for an empty hand.
     * @param sneaking Whether the player sneaks.
     * @param target   What they clicked, or {@code null} for the air.
     */
    @Event("player_use")
    public record PlayerUse(
        @OneOf({ MAIN, OFF }) String hand, @Index int slot, @Nullable String item, boolean sneaking,
        PlayerAPI.@Nullable PlayerTarget target
    ) {
    }

    /**
     * The player left-clicked: started to dig a block, attacked an entity, or swung into the air.
     *
     * @param slot     The slot of the main hand.
     * @param item     The item in the main hand, or {@code null} for an empty hand.
     * @param sneaking Whether the player sneaks.
     * @param target   What they clicked, or {@code null} for the air.
     */
    @Event("player_attack")
    public record PlayerAttack(@Index int slot, @Nullable String item, boolean sneaking, PlayerAPI.@Nullable PlayerTarget target) {
    }

    /**
     * Items in the player's inventory changed: moved, dropped, picked up, used up or changed in any other way. At most
     * one event per tick, with every slot that changed.
     *
     * @param slots The slots that changed.
     */
    @Event("player_inventory")
    public record PlayerInventory(List<@Index Integer> slots) {
    }

    /**
     * The player took damage.
     *
     * @param amount   The damage taken, after armour, in half hearts.
     * @param source   The damage type ({@code "minecraft:on_fire"}, {@code "minecraft:mob_attack"}, …).
     * @param attacker The attacker's entity type ({@code "minecraft:zombie"}), or {@code null}.
     * @param health   The health left, in half hearts.
     */
    @Event("player_damage")
    public record PlayerDamage(double amount, String source, @Nullable String attacker, double health) {
    }

    /**
     * The player started or stopped burning.
     *
     * @param burning Whether they burn now.
     */
    @Event("player_burning")
    public record PlayerBurning(boolean burning) {
    }

    /**
     * An effect of the player was added, removed (also when it ran out) or changed (a stronger level, more time).
     *
     * @param name      The effect ({@code "minecraft:speed"}).
     * @param change    {@code "added"}, {@code "removed"} or {@code "changed"}.
     * @param amplifier The level, from 0; the last one for a removed effect.
     * @param duration  The ticks left, {@code -1} for ever; 0 for a removed effect.
     */
    @Event("player_effect")
    public record PlayerEffect(String name, @OneOf({ ADDED, REMOVED, CHANGED }) String change, int amplifier, int duration) {
    }
}

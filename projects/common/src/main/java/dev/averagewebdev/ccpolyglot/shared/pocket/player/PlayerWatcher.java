// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.player;

import dev.averagewebdev.ccpolyglot.shared.pocket.items.PocketComputerItem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

/**
 * What a pocket computer saw of the player carrying it on the last tick (#104 P6): the inventory, whether they burn,
 * their effects. Each tick it compares and queues the events for what changed, so changes from anywhere (the player,
 * commands, other mods) are seen alike, with no hooks on the loaders.
 * <p>
 * It starts afresh, without events, when the player changes, the upgrade comes or the server switch turns the events
 * back on: equipping the upgrade does not report 41 changed slots.
 */
public final class PlayerWatcher {
    private @Nullable ServerPlayer player;
    private int lastTick = Integer.MIN_VALUE;
    private final ItemStack[] items = new ItemStack[PlayerAccess.SIZE];
    private boolean onFire;
    private final Map<String, Seen> effects = new TreeMap<>();

    private record Seen(int amplifier, int duration) {
    }

    /** Forget the player: the next tick only looks. */
    public void reset() {
        player = null;
    }

    /**
     * Compare the player with the last tick and queue the events for what changed.
     *
     * @param player The player carrying the pocket computer.
     * @param tick   The server's tick, so that a second call in the same tick does nothing.
     * @param queue  Where the events go.
     */
    public void tick(ServerPlayer player, int tick, Consumer<Record> queue) {
        if (tick == lastTick) return;
        lastTick = tick;

        if (this.player != player) {
            this.player = player;
            look(player);
            return;
        }

        var inventory = player.getInventory();
        var changed = new ArrayList<Integer>();
        for (var slot = 0; slot < items.length; slot++) {
            var stack = inventory.getItem(slot);
            if (same(items[slot], stack)) continue;
            items[slot] = stack.copy();
            changed.add(slot);
        }
        if (!changed.isEmpty()) queue.accept(new PlayerEvents.PlayerInventory(changed));

        var burning = player.isOnFire();
        if (burning != onFire) {
            onFire = burning;
            queue.accept(new PlayerEvents.PlayerBurning(burning));
        }

        var now = effects(player);
        for (var entry : now.entrySet()) {
            var old = effects.get(entry.getKey());
            var seen = entry.getValue();
            if (old == null) {
                queue.accept(new PlayerEvents.PlayerEffect(entry.getKey(), PlayerEvents.ADDED, seen.amplifier(), seen.duration()));
            } else if (changed(old, seen)) {
                queue.accept(new PlayerEvents.PlayerEffect(entry.getKey(), PlayerEvents.CHANGED, seen.amplifier(), seen.duration()));
            }
        }
        for (var entry : effects.entrySet()) {
            if (!now.containsKey(entry.getKey())) {
                queue.accept(new PlayerEvents.PlayerEffect(entry.getKey(), PlayerEvents.REMOVED, entry.getValue().amplifier(), 0));
            }
        }
        effects.clear();
        effects.putAll(now);
    }

    private void look(ServerPlayer player) {
        var inventory = player.getInventory();
        for (var slot = 0; slot < items.length; slot++) items[slot] = inventory.getItem(slot).copy();
        onFire = player.isOnFire();
        effects.clear();
        effects.putAll(effects(player));
    }

    private static Map<String, Seen> effects(ServerPlayer player) {
        var result = new TreeMap<String, Seen>();
        for (var effect : player.getActiveEffects()) {
            result.put(effect.getEffect().getRegisteredName(), new Seen(effect.getAmplifier(), effect.getDuration()));
        }
        return result;
    }

    /** A stronger or weaker level, or more time than the tick took away (a refresh, made endless or finite). */
    private static boolean changed(Seen old, Seen now) {
        if (old.amplifier() != now.amplifier()) return true;
        var wasEndless = old.duration() == MobEffectInstance.INFINITE_DURATION;
        var isEndless = now.duration() == MobEffectInstance.INFINITE_DURATION;
        return wasEndless != isEndless || (!isEndless && now.duration() > old.duration());
    }

    /**
     * Whether a slot holds the same as before. A pocket computer's own data (on, light, energy) changes all the time:
     * only its kind and count count.
     */
    private static boolean same(ItemStack before, ItemStack now) {
        if (before.getItem() instanceof PocketComputerItem && now.getItem() instanceof PocketComputerItem) {
            return before.getItem() == now.getItem() && before.getCount() == now.getCount();
        }
        return ItemStack.matches(before, now);
    }
}

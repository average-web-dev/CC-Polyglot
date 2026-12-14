// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.upgrade;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * An upgrade (#97): which items it is, which carriers take it, the attribute modifiers it applies and an optional hook.
 * Defined by data, one file per definition in {@code data/<namespace>/cc_polyglot/upgrade/}.
 *
 * @param item      The items that are this upgrade: an id, a {@code #tag} or a list.
 * @param carriers  The kinds of carrier that take it.
 * @param modifiers The attribute modifiers it applies, once per slot it is in.
 * @param hook      The code it runs, if any.
 */
public record UpgradeDefinition(
    HolderSet<Item> item, List<CarrierKind> carriers, List<UpgradeModifier> modifiers, Optional<Holder<UpgradeHook>> hook
) {
    private static final Logger LOG = LogUtils.getLogger();

    /** The registry of definitions, loaded from datapacks and synced to clients. */
    public static final ResourceKey<Registry<UpgradeDefinition>> REGISTRY = ResourceKey.createRegistryKey(ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "upgrade"));

    public static final Codec<UpgradeDefinition> CODEC = RecordCodecBuilder.create(i -> i.group(
        RegistryCodecs.homogeneousList(Registries.ITEM).fieldOf("item").forGetter(UpgradeDefinition::item),
        CarrierKind.CODEC.listOf(1, CarrierKind.values().length).fieldOf("carriers").forGetter(UpgradeDefinition::carriers),
        UpgradeModifier.CODEC.listOf().optionalFieldOf("modifiers", List.of()).forGetter(UpgradeDefinition::modifiers),
        UpgradeHook.CODEC.optionalFieldOf("hook").forGetter(UpgradeDefinition::hook)
    ).apply(i, UpgradeDefinition::new));

    /** Items several definitions claim, warned about once. */
    private static final Set<Item> warned = ConcurrentHashMap.newKeySet();

    public UpgradeDefinition {
        carriers = List.copyOf(carriers);
        modifiers = List.copyOf(modifiers);
    }

    /**
     * Whether a carrier of this kind takes this upgrade.
     *
     * @param kind The kind of carrier.
     * @return Whether it does.
     */
    public boolean fits(CarrierKind kind) {
        return carriers.contains(kind);
    }

    /**
     * Find the upgrade an item is for a kind of carrier: the first definition by id whose items hold it. Several
     * definitions for one item are logged once.
     *
     * @param registries The registries, with the definitions.
     * @param stack      The item.
     * @param kind       The kind of carrier.
     * @return The definition, or {@code null} if the item is no upgrade for that carrier.
     */
    public static @Nullable UpgradeDefinition find(HolderLookup.Provider registries, ItemStack stack, CarrierKind kind) {
        if (stack.isEmpty()) return null;

        var definitions = registries.lookup(REGISTRY);
        if (definitions.isEmpty()) return null;

        var item = stack.getItemHolder();
        var matches = definitions.get().listElements()
            .filter(x -> x.value().fits(kind) && x.value().item().contains(item))
            .sorted(Comparator.comparing(x -> x.key().location()))
            .toList();
        if (matches.isEmpty()) return null;
        if (matches.size() > 1 && warned.add(stack.getItem())) {
            LOG.warn("Several upgrade definitions are for {} on a {}: {}; using the first", item.getRegisteredName(), kind.getSerializedName(),
                matches.stream().map(x -> x.key().location().toString()).toList());
        }
        return matches.getFirst().value();
    }
}

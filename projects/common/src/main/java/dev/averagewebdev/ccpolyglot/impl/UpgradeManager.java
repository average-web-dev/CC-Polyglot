// SPDX-FileCopyrightText: 2021 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.impl;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeBase;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeType;
import dev.averagewebdev.ccpolyglot.shared.util.SafeDispatchCodec;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.RegistryFixedCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.Optional;
import java.util.function.Function;

/**
 * Manages turtle and pocket computer upgrades.
 *
 * @param <T> The type of upgrade.
 * @see TurtleUpgrades
 * @see PocketUpgrades
 */
public final class UpgradeManager<T extends UpgradeBase> {
    private final ResourceKey<Registry<T>> registry;
    private final Codec<T> upgradeCodec;
    private final Codec<UpgradeData<T>> dataCodec;
    private final StreamCodec<RegistryFriendlyByteBuf, UpgradeData<T>> dataStreamCodec;

    /**
     * Rewrites saved upgrade data from older versions before it is decoded.
     */
    interface LegacyData {
        LegacyData NONE = new LegacyData() {
            @Override
            public <D> Dynamic<D> fix(Dynamic<D> data) {
                return data;
            }
        };

        /**
         * Rewrite saved upgrade data: an upgrade id alone, or a map with {@code id}, {@code item} and
         * {@code components}.
         *
         * @param data The saved data.
         * @param <D>  The type of the serialised data.
         * @return The data as the current version saves it.
         */
        <D> Dynamic<D> fix(Dynamic<D> data);
    }

    UpgradeManager(
        ResourceKey<Registry<UpgradeType<? extends T>>> typeRegistry,
        ResourceKey<Registry<T>> registry,
        Function<T, UpgradeType<? extends T>> getType
    ) {
        this(typeRegistry, registry, getType, LegacyData.NONE);
    }

    UpgradeManager(
        ResourceKey<Registry<UpgradeType<? extends T>>> typeRegistry,
        ResourceKey<Registry<T>> registry,
        Function<T, UpgradeType<? extends T>> getType,
        LegacyData legacy
    ) {
        this.registry = registry;

        upgradeCodec = SafeDispatchCodec.ofRegistry(typeRegistry, getType, UpgradeType::codec);

        var holderCodec = RegistryFixedCodec.create(registry).xmap(x -> (Holder.Reference<T>) x, x -> x);
        Codec<UpgradeData<T>> fullCodec = RecordCodecBuilder.create(i -> i.group(
            holderCodec.fieldOf("id").forGetter(UpgradeData::holder),
            ItemStack.CODEC.optionalFieldOf("item").forGetter(x -> Optional.of(x.getUpgradeItem())),
            DataComponentPatch.CODEC.optionalFieldOf("components", DataComponentPatch.EMPTY).forGetter(UpgradeData::data)
        ).apply(i, (u, s, c) -> s.isPresent() ? UpgradeData.of(u, s.get(), c) : UpgradeData.of(u, c)));
        dataCodec = fixing(Codec.withAlternative(fullCodec, holderCodec, UpgradeData::ofDefault), legacy);

        dataStreamCodec = StreamCodec.composite(
            ByteBufCodecs.holderRegistry(registry).map(x -> (Holder.Reference<T>) x, x -> x), UpgradeData::holder,
            ItemStack.STREAM_CODEC, UpgradeData::getUpgradeItem,
            DataComponentPatch.STREAM_CODEC, UpgradeData::data,
            UpgradeData::of
        );
    }

    private static <U> Codec<U> fixing(Codec<U> codec, LegacyData legacy) {
        if (legacy == LegacyData.NONE) return codec;
        return new Codec<>() {
            @Override
            public <D> DataResult<Pair<U, D>> decode(DynamicOps<D> ops, D input) {
                return codec.decode(ops, legacy.fix(new Dynamic<>(ops, input)).getValue());
            }

            @Override
            public <D> DataResult<D> encode(U input, DynamicOps<D> ops, D prefix) {
                return codec.encode(input, ops, prefix);
            }
        };
    }

    /**
     * The codec for an upgrade instance.
     *
     * @return The instance codec.
     */
    public Codec<T> upgradeCodec() {
        return upgradeCodec;
    }

    /**
     * The codec for an upgrade and its associated data.
     *
     * @return The upgrade data codec.
     */
    public Codec<UpgradeData<T>> upgradeDataCodec() {
        return dataCodec;
    }

    /**
     * The stream codec for an upgrade and its associated data.
     *
     * @return The upgrade data codec.
     */
    public StreamCodec<RegistryFriendlyByteBuf, UpgradeData<T>> upgradeDataStreamCodec() {
        return dataStreamCodec;
    }

    public String getOwner(Holder.Reference<T> upgrade) {
        var ns = upgrade.key().identifier().getNamespace();
        return ns.equals("minecraft") ? CCPolyglotAPI.MOD_ID : ns;

        // TODO: Would be nice if we could use the registration info here.
    }

    /**
<<<<<<< HEAD
     * The upgrade of one item of a stack: equipping or crafting takes a single item from it, with its components.
     *
     * @param registries The registries.
     * @param stack      The stack, of any size.
     * @return The upgrade with that one item, or {@code null} if the item is no upgrade.
     */
=======
     * Determine our "creator mod" from a list of upgrades.
     * <p>
     * We attempt to find the first non-vanilla/non-CC upgrade.
     *
     * @param first  The first upgrade.
     * @param second The second upgrade.
     * @return The owning mod id of this item.
     */
    public String getOwner(@Nullable UpgradeData<T> first, @Nullable UpgradeData<T> second) {
        if (first != null) {
            var mod = getOwner(first.holder());
            if (!mod.equals(CCPolyglotAPI.MOD_ID)) return mod;
        }

        if (second != null) {
            var mod = getOwner(second.holder());
            if (!mod.equals(CCPolyglotAPI.MOD_ID)) return mod;
        }

        return CCPolyglotAPI.MOD_ID;
    }

>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
    @Nullable
    public UpgradeData<T> get(HolderLookup.Provider registries, ItemStack stack) {
        return stack.isEmpty() ? null : get(registries.lookupOrThrow(registry), stack);
    }

    @Nullable
    public UpgradeData<T> get(HolderLookup<T> registries, ItemStack stack) {
        if (stack.isEmpty()) return null;
        var item = stack.copyWithCount(1);

        return registries.listElements()
            .filter(holder -> {
                var upgrade = holder.value();
<<<<<<< HEAD
                return upgrade.isUpgradeItem(item) && upgrade.isItemSuitable(item);
            })
            // An upgrade whose crafting ingredient names the item wins over one that takes any suitable item.
            .min(Comparator.comparing(holder -> !holder.value().getCraftingIngredient().test(item)))
            .map(x -> UpgradeData.of(x, item, x.value().getUpgradeData(item)))
=======
                var craftingStack = upgrade.getCraftingItem();
                return craftingStack.is(stack.getItem()) && upgrade.isItemSuitable(stack);
            })
            .findAny()
            .map(x -> UpgradeData.of(x, x.value().getUpgradeData(ItemStackTemplate.fromNonEmptyStack(stack))))
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
            .orElse(null);
    }

    public static Component getName(String baseString, @Nullable UpgradeBase first, @Nullable UpgradeBase second) {
        if (first != null && second != null) {
            return Component.translatable(baseString + ".upgraded_twice", second.getAdjective(), first.getAdjective());
        } else if (first != null) {
            return Component.translatable(baseString + ".upgraded", first.getAdjective());
        } else if (second != null) {
            return Component.translatable(baseString + ".upgraded", second.getAdjective());
        } else {
            return Component.translatable(baseString);
        }
    }
}

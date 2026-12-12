// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.details;

import dev.averagewebdev.ccpolyglot.api.detail.Detail;
import dev.averagewebdev.ccpolyglot.api.detail.VanillaDetailRegistries;
import dev.averagewebdev.ccpolyglot.api.scripting.OpenFields;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.jspecify.annotations.Nullable;

import java.util.Set;

/**
 * Data providers for entities.
 *
 * @see VanillaDetailRegistries#ENTITY
 */
public class EntityDetails {
    /**
     * Information about an entity ({@code commands.getEntities()}).
     *
     * @param name        The entity type's id, e.g. {@code "minecraft:cow"}.
     * @param displayName The entity's name; only in the full details.
     * @param tags        Every tag id of the entity's type; only in the full details.
     * @param health      The health of a living entity.
     * @param maxHealth   The maximum health of a living entity.
     * @cc.open Other mods' detail providers add their own fields.
     * @cc-r.interface
     */
    @OpenFields
    public record EntityDetail(
        String name, @Nullable String displayName, @Nullable Set<String> tags, @Nullable Float health,
        @Nullable Float maxHealth
    ) {
    }

    /** The full details of an entity, through the registry (other mods' fields included). */
    @SuppressWarnings("unchecked")
    public static Detail<EntityDetail> details(HolderLookup.Provider registries, Entity entity) {
        return (Detail<EntityDetail>) VanillaDetailRegistries.ENTITY.getDetails(registries, entity);
    }

    public static EntityDetail basic(Entity entity) {
        return new EntityDetail(DetailHelpers.getId(BuiltInRegistries.ENTITY_TYPE, entity.getType()), null, null, null, null);
    }

    @SuppressWarnings("deprecation")
    public static EntityDetail full(Entity entity) {
        var living = entity instanceof LivingEntity l ? l : null;
        return new EntityDetail(
            DetailHelpers.getId(BuiltInRegistries.ENTITY_TYPE, entity.getType()), entity.getName().getString(),
            DetailHelpers.getTags(entity.getType().builtInRegistryHolder()),
            living == null ? null : living.getHealth(), living == null ? null : living.getMaxHealth()
        );
    }
}

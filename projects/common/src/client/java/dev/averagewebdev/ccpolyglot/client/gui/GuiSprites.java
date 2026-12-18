// SPDX-FileCopyrightText: 2023 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.gui;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.client.render.ComputerBorderRenderer;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerFamily;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierTier;
import net.minecraft.resources.ResourceLocation;
import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.stream.Stream;

/**
 * Sprite sheet for all GUI texutres in the mod.
 */
public final class GuiSprites {
    public static final ButtonTextures TURNED_OFF = button("turned_off");
    public static final ButtonTextures TURNED_ON = button("turned_on");
    public static final ButtonTextures TERMINATE = button("terminate");

    public static final ComputerTextures COMPUTER_NORMAL = computer("normal", true, true);
    public static final ComputerTextures COMPUTER_ADVANCED = computer("advanced", true, true);
    public static final ComputerTextures COMPUTER_COMMAND = computer("command", false, true);
    public static final ComputerTextures COMPUTER_COLOUR = computer("colour", true, false);
    public static final ComputerTextures COMPUTER_NETHERITE = computer("netherite", true, true);

    private GuiSprites() {
    }

    private static ButtonTextures button(String name) {
        return new ButtonTextures(
            ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "buttons/" + name),
            ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "buttons/" + name + "_hover")
        );
    }

    private static ComputerTextures computer(String name, boolean pocket, boolean sidebar) {
        return new ComputerTextures(
            ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "gui/border_" + name),
            pocket ? ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "gui/pocket_bottom_" + name) : null,
            sidebar ? ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "gui/sidebar_" + name) : null
        );
    }

    /**
     * Get the appropriate textures to use for a particular computer family.
     *
     * @param family The computer family.
     * @return The family-specific textures.
     */
    public static ComputerTextures getComputerTextures(ComputerFamily family) {
        return switch (family) {
            case NORMAL -> COMPUTER_NORMAL;
            case ADVANCED -> COMPUTER_ADVANCED;
            case COMMAND -> COMPUTER_COMMAND;
        };
    }

    /**
     * Get the textures for a carrier, whose tier may set it apart from its family.
     *
     * @param family The computer family.
     * @param tier   The carrier's tier.
     * @return The carrier's textures.
     */
    public static ComputerTextures getComputerTextures(ComputerFamily family, CarrierTier tier) {
        return tier == CarrierTier.NETHERITE ? COMPUTER_NETHERITE : getComputerTextures(family);
    }

    /**
     * A set of sprites for a button, with both a normal and "active" state.
     *
     * @param normal The normal texture for the button.
     * @param active The texture for the button when it is active (hovered or focused).
     */
    public record ButtonTextures(ResourceLocation normal, ResourceLocation active) {
        public ResourceLocation get(boolean isActive) {
            return isActive ? active : normal;
        }
    }

    /**
     * Set the set of sprites for a computer family.
     *
     * @param border       The texture for the computer's border.
     * @param pocketBottom The texture for the bottom of a pocket computer.
     * @param sidebar      The texture for the computer sidebar.
     * @see ComputerBorderRenderer
     */
    public record ComputerTextures(
        ResourceLocation border,
        @Nullable ResourceLocation pocketBottom,
        @Nullable ResourceLocation sidebar
    ) {
        public Stream<ResourceLocation> textures() {
            return Stream.of(border, pocketBottom, sidebar).filter(Objects::nonNull);
        }
    }
}

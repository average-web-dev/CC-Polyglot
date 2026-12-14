// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.client.gui;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.client.gui.widgets.ComputerSidebar;
import dev.averagewebdev.ccpolyglot.client.gui.widgets.TerminalWidget;
import dev.averagewebdev.ccpolyglot.core.util.Nullability;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerFamily;
import dev.averagewebdev.ccpolyglot.shared.computer.inventory.AbstractComputerMenu;
import dev.averagewebdev.ccpolyglot.shared.turtle.inventory.TurtleMenu;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static dev.averagewebdev.ccpolyglot.shared.turtle.inventory.TurtleMenu.*;

/**
 * The GUI for turtles.
 */
public class TurtleScreen extends AbstractComputerScreen<TurtleMenu> {
    private static final ResourceLocation BACKGROUND_NORMAL = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "textures/gui/turtle_normal.png");
    private static final ResourceLocation BACKGROUND_ADVANCED = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "textures/gui/turtle_advanced.png");

    private static final ResourceLocation SELECTED_NORMAL = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "turtle_normal_selected_slot");
    private static final ResourceLocation SELECTED_ADVANCED = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "turtle_advanced_selected_slot");

    /**
     * The furnace's flame and its empty outline, taken from vanilla's textures when the GUI atlas is built: their grey
     * background becomes transparent and their dark grey a shadow, so they fit the advanced turtle's colours too.
     *
     * @see #FLAME_PALETTE_KEY
     */
    public static final ResourceLocation FLAME_TEXTURE = ResourceLocation.withDefaultNamespace("gui/sprites/container/furnace/lit_progress");
    public static final ResourceLocation FURNACE_TEXTURE = ResourceLocation.withDefaultNamespace("gui/container/furnace");
    /** Vanilla's two greys around and in the furnace's flame, mapped to transparent and to a shadow by {@link #FLAME_PALETTE}. */
    public static final ResourceLocation FLAME_PALETTE_KEY = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "gui/flame_palette_key");
    public static final ResourceLocation FLAME_PALETTE = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "gui/flame_palette");
    public static final String FLAME_SUFFIX = CCPolyglotAPI.MOD_ID;

    private static final ResourceLocation FLAME = FLAME_TEXTURE.withSuffix("_" + FLAME_SUFFIX);
    private static final ResourceLocation FURNACE_SHADOW = FURNACE_TEXTURE.withSuffix("_" + FLAME_SUFFIX);
    // Where the empty flame is in vanilla's furnace background.
    private static final int FURNACE_SIZE = 256;
    private static final int FURNACE_FLAME_U = 56;
    private static final int FURNACE_FLAME_V = 36;
    private static final ResourceLocation ENERGY = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "turtle_energy");

    private static final int TEX_WIDTH = 282;
    private static final int TEX_HEIGHT = 217;

    private static final int FULL_TEX_SIZE = 512;

    public TurtleScreen(TurtleMenu container, Inventory player, Component title) {
        super(container, player, title, BORDER);

        imageWidth = TEX_WIDTH + AbstractComputerMenu.SIDEBAR_WIDTH;
        imageHeight = TEX_HEIGHT;
    }

    @Override
    protected TerminalWidget createTerminal() {
        return new TerminalWidget(
            terminalData, computerInput, computerActions,
            leftPos + BORDER + AbstractComputerMenu.SIDEBAR_WIDTH, topPos + BORDER
        );
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTicks, int mouseX, int mouseY) {
        var advanced = family == ComputerFamily.ADVANCED;
        var texture = advanced ? BACKGROUND_ADVANCED : BACKGROUND_NORMAL;
        graphics.blit(texture, leftPos + AbstractComputerMenu.SIDEBAR_WIDTH, topPos, 0, 0, 0, TEX_WIDTH, TEX_HEIGHT, FULL_TEX_SIZE, FULL_TEX_SIZE);

        // Render selected slot
        var slot = getMenu().getSelectedSlot();
        if (slot >= 0) {
            var slotX = slot % 4;
            var slotY = slot / 4;
            graphics.blitSprite(
                advanced ? SELECTED_ADVANCED : SELECTED_NORMAL,
                leftPos + TURTLE_START_X - 2 + slotX * 18, topPos + PLAYER_START_Y - 2 + slotY * 18, 0, 22, 22
            );
        }

        renderBurner(graphics);

        // Render sidebar
        graphics.blitSprite(
            Nullability.assertNonNull(GuiSprites.getComputerTextures(family).sidebar()),
            leftPos, topPos + sidebarYOffset, AbstractComputerMenu.SIDEBAR_WIDTH, ComputerSidebar.HEIGHT
        );
    }

    private void renderBurner(GuiGraphics graphics) {
        // The flame as a furnace draws it, shrinking from the top as it burns, over its shadow.
        var flameX = leftPos + FLAME_X;
        var flameY = topPos + FLAME_Y;
        graphics.blitSprite(FURNACE_SHADOW, FURNACE_SIZE, FURNACE_SIZE, FURNACE_FLAME_U, FURNACE_FLAME_V, flameX, flameY, FLAME_SIZE, FLAME_SIZE);
        var flame = menu.getFeeder() != null ? 1 : menu.getFlame();
        if (flame > 0) {
            var height = Mth.ceil(flame * (FLAME_SIZE - 1)) + 1;
            graphics.blitSprite(FLAME, FLAME_SIZE, FLAME_SIZE, 0, FLAME_SIZE - height, flameX, flameY + FLAME_SIZE - height, FLAME_SIZE, height);
        }

        // The energy gauge, filled from the bottom.
        var capacity = menu.getEnergyCapacity();
        if (capacity > 0) {
            var height = (int) Math.min(ENERGY_HEIGHT, (long) menu.getEnergy() * ENERGY_HEIGHT / capacity);
            if (height == 0 && menu.getEnergy() > 0) height = 1;
            if (height > 0) {
                graphics.blitSprite(
                    ENERGY, ENERGY_WIDTH, ENERGY_HEIGHT, 0, ENERGY_HEIGHT - height,
                    leftPos + ENERGY_X, topPos + ENERGY_Y + ENERGY_HEIGHT - height, ENERGY_WIDTH, height
                );
            }
        }
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderTooltip(graphics, mouseX, mouseY);
        if (!menu.getCarried().isEmpty() || hoveredSlot != null && hoveredSlot.hasItem()) return;

        List<Component> lines = new ArrayList<>();
        if (isHovering(ENERGY_X - 1, ENERGY_Y - 1, ENERGY_WIDTH + 2, ENERGY_HEIGHT + 2, mouseX, mouseY)) {
            var format = NumberFormat.getIntegerInstance(Locale.ROOT);
            lines.add(Component.translatable("gui.cc_polyglot.turtle.energy", format.format(menu.getEnergy()), format.format(menu.getEnergyCapacity())));
        } else if (isHovering(FLAME_X, FLAME_Y, FLAME_SIZE, FLAME_SIZE, mouseX, mouseY)) {
            var feeder = menu.getFeeder();
            var flame = menu.getFlame();
            if (feeder != null) {
                lines.add(Component.translatable(feeder == TurtleSide.LEFT ? "gui.cc_polyglot.turtle.flame.fed_left" : "gui.cc_polyglot.turtle.flame.fed_right"));
            } else if (flame > 0) {
                lines.add(Component.translatable("gui.cc_polyglot.turtle.flame.burning", Mth.ceil(flame * 100)));
            } else {
                lines.add(Component.translatable("gui.cc_polyglot.turtle.flame.out"));
            }
            if ((feeder != null || flame > 0) && menu.getEnergy() >= menu.getEnergyCapacity()) {
                lines.add(Component.translatable("gui.cc_polyglot.turtle.flame.paused"));
            }
        }
        if (!lines.isEmpty()) graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
    }
}

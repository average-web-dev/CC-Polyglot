// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.client.gui;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.client.gui.widgets.ComputerSidebar;
import dev.averagewebdev.ccpolyglot.client.gui.widgets.PageTab;
import dev.averagewebdev.ccpolyglot.client.gui.widgets.TerminalWidget;
import dev.averagewebdev.ccpolyglot.core.util.Nullability;
import dev.averagewebdev.ccpolyglot.shared.computer.inventory.AbstractComputerMenu;
import dev.averagewebdev.ccpolyglot.shared.turtle.inventory.TurtleMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import org.jspecify.annotations.Nullable;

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
    private static final ResourceLocation BACKGROUND_NETHERITE = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "textures/gui/turtle_netherite.png");

    private static final ResourceLocation SELECTED_NORMAL = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "turtle_normal_selected_slot");
    private static final ResourceLocation SELECTED_ADVANCED = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "turtle_advanced_selected_slot");
    private static final ResourceLocation SELECTED_NETHERITE = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "turtle_netherite_selected_slot");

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

    // The panel's colour inside the terminal's frame on the modules page, as the texture's panel around it.
    private static final int PANEL_NORMAL = 0xFFC5C5C5;
    private static final int PANEL_ADVANCED = 0xFFC7C86E;
    private static final int PANEL_NETHERITE = 0xFF5E5660;
    private static final int LABEL_COLOUR = 0xFF404040;
    // An empty slot's box in the texture: the player inventory's first slot.
    private static final int SLOT_U = PLAYER_START_X - 1 - AbstractComputerMenu.SIDEBAR_WIDTH;
    private static final int SLOT_V = PLAYER_START_Y;
    private static final int SLOT_SIZE = 18;

    // The window of a 4 × 4 turtle; a larger inventory's texture is larger by the menu's growth (Q10).
    private static final int TEX_WIDTH = 282;
    private static final int TEX_HEIGHT = 217;

    private static final int FULL_TEX_SIZE = 512;

    // The crafting page's arrow, drawn as a crafting table's: a shaft and a head pointing at the result.
    private static final int ARROW_COLOUR = 0xFF8B8B8B;
    private static final int ARROW_SHAFT = 6;

    private @Nullable PageTab craftingTab;

    public TurtleScreen(TurtleMenu container, Inventory player, Component title) {
        super(container, player, title, BORDER);

        imageWidth = TEX_WIDTH + container.getGrowth() + AbstractComputerMenu.SIDEBAR_WIDTH;
        imageHeight = TEX_HEIGHT + container.getGrowth();
    }

    @Override
    protected void init() {
        super.init();

        var sidebar = Nullability.assertNonNull(GuiSprites.getComputerTextures(family, menu.getTier()).sidebar());
        var y = topPos + sidebarYOffset + ComputerSidebar.HEIGHT + PageTab.GAP;
        addRenderableWidget(new PageTab(
            leftPos, y, sidebar, PageTab.TERMINAL_ICON, Component.translatable("gui.cc_polyglot.turtle.page.terminal"),
            () -> menu.getPage() == PAGE_TERMINAL, () -> showPage(PAGE_TERMINAL)
        ));
        addRenderableWidget(new PageTab(
            leftPos, y + PageTab.HEIGHT + PageTab.GAP, sidebar, PageTab.MODULES_ICON, Component.translatable("gui.cc_polyglot.turtle.page.modules"),
            () -> menu.getPage() == PAGE_MODULES, () -> showPage(PAGE_MODULES)
        ));
        craftingTab = addRenderableWidget(new PageTab(
            leftPos, y + 2 * (PageTab.HEIGHT + PageTab.GAP), sidebar, PageTab.CRAFTING_ICON, Component.translatable("gui.cc_polyglot.turtle.page.crafting"),
            () -> menu.getPage() == PAGE_CRAFTING, () -> showPage(PAGE_CRAFTING)
        ));
        craftingTab.visible = menu.hasCrafting();
        showPage(menu.getPage());
    }

    @Override
    public void containerTick() {
        super.containerTick();
        // The crafting tab is there only with the crafting upgrade; its page closes when the upgrade goes.
        var crafting = menu.hasCrafting();
        if (craftingTab != null) craftingTab.visible = crafting;
        if (!crafting && menu.getPage() == PAGE_CRAFTING) showPage(PAGE_TERMINAL);
    }

    /**
     * Show a page, telling the server, which shows a page's slots only while it is up. The
     * hidden terminal loses the focus, which lets go of held keys and buttons; the computer runs on meanwhile.
     */
    private void showPage(int page) {
        if (page != menu.getPage()) {
            var player = minecraft().player;
            if (player != null) menu.clickMenuButton(player, page);
            minecraft().gameMode.handleInventoryButtonClick(menu.containerId, page);
        }

        var terminal = getTerminal();
        terminal.visible = page == PAGE_TERMINAL;
        setFocused(terminal.visible ? terminal : null);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        var changed = super.mouseClicked(x, y, button);
        // A tab takes the focus when clicked: give it back to the terminal, or to nothing on the other pages.
        if (getFocused() instanceof PageTab) setFocused(menu.getPage() == PAGE_TERMINAL ? getTerminal() : null);
        return changed;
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
        var tier = menu.getTier();
        var texture = switch (tier) {
            case BASIC -> BACKGROUND_NORMAL;
            case ADVANCED -> BACKGROUND_ADVANCED;
            case NETHERITE -> BACKGROUND_NETHERITE;
        };
        var growth = menu.getGrowth();
        graphics.blit(
            texture, leftPos + AbstractComputerMenu.SIDEBAR_WIDTH, topPos, 0, 0, 0,
            TEX_WIDTH + growth, TEX_HEIGHT + growth, FULL_TEX_SIZE, FULL_TEX_SIZE
        );

        // The turtle's inventory, as many slots as its tier has, and the selected one
        for (var slot = 0; slot < menu.getInventorySize(); slot++) renderBox(graphics, texture, menu.inventoryX(slot), menu.inventoryY(slot));
        var slot = getMenu().getSelectedSlot();
        if (slot >= 0 && slot < menu.getInventorySize()) {
            graphics.blitSprite(
                switch (tier) {
                    case BASIC -> SELECTED_NORMAL;
                    case ADVANCED -> SELECTED_ADVANCED;
                    case NETHERITE -> SELECTED_NETHERITE;
                },
                leftPos + menu.inventoryX(slot) - 2, topPos + menu.inventoryY(slot) - 2, 0, 22, 22
            );
        }

        renderBurner(graphics);
        var panel = switch (tier) {
            case BASIC -> PANEL_NORMAL;
            case ADVANCED -> PANEL_ADVANCED;
            case NETHERITE -> PANEL_NETHERITE;
        };
        if (menu.getPage() == PAGE_MODULES) renderModulesPage(graphics, texture, panel);
        if (menu.getPage() == PAGE_CRAFTING) renderCraftingPage(graphics, texture, panel);

        // Render sidebar
        graphics.blitSprite(
            Nullability.assertNonNull(GuiSprites.getComputerTextures(family, tier).sidebar()),
            leftPos, topPos + sidebarYOffset, AbstractComputerMenu.SIDEBAR_WIDTH, ComputerSidebar.HEIGHT
        );
    }

    private void renderModulesPage(GuiGraphics graphics, ResourceLocation texture, int panel) {
        graphics.fill(leftPos + PAGE_X, topPos + PAGE_Y, leftPos + PAGE_X + PAGE_WIDTH, topPos + PAGE_Y + PAGE_HEIGHT, panel);
        for (var slot = 0; slot < menu.getUpgradeSlots(); slot++) renderSlotBox(graphics, texture, slot, UPGRADES_Y);
        for (var slot = 0; slot < menu.getModuleSlots(); slot++) renderSlotBox(graphics, texture, slot, MODULES_Y);
    }

    private void renderCraftingPage(GuiGraphics graphics, ResourceLocation texture, int panel) {
        graphics.fill(leftPos + PAGE_X, topPos + PAGE_Y, leftPos + PAGE_X + PAGE_WIDTH, topPos + PAGE_Y + PAGE_HEIGHT, panel);
        for (var slot = 0; slot < 9; slot++) renderBox(graphics, texture, GRID_X + slot % 3 * SLOT_SIZE, GRID_Y + slot / 3 * SLOT_SIZE);
        renderBox(graphics, texture, RESULT_X, RESULT_Y);

        var x = leftPos + ARROW_X;
        var middle = topPos + ARROW_Y + ARROW_HEIGHT / 2;
        var head = ARROW_HEIGHT / 2 + 1;
        graphics.fill(x, middle - ARROW_SHAFT / 2, x + ARROW_WIDTH - head, middle + ARROW_SHAFT / 2, ARROW_COLOUR);
        for (var i = 0; i < head; i++) {
            graphics.fill(x + ARROW_WIDTH - head + i, middle - (head - 1 - i), x + ARROW_WIDTH - head + i + 1, middle + (head - i), ARROW_COLOUR);
        }
    }

    private void renderSlotBox(GuiGraphics graphics, ResourceLocation texture, int slot, int top) {
        renderBox(graphics, texture, TurtleMenu.slotX(slot) - 1, TurtleMenu.slotY(top, slot) - 1);
    }

    /** An empty slot's box from the texture, its top left at (x, y) of the screen. */
    private void renderBox(GuiGraphics graphics, ResourceLocation texture, int x, int y) {
        graphics.blit(texture, leftPos + x, topPos + y, 0, SLOT_U, SLOT_V, SLOT_SIZE, SLOT_SIZE, FULL_TEX_SIZE, FULL_TEX_SIZE);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        if (menu.getPage() == PAGE_CRAFTING) {
            graphics.drawString(font, Component.translatable("gui.cc_polyglot.turtle.crafting"), GRID_X, GRID_LABEL_Y, LABEL_COLOUR, false);
            return;
        }
        if (menu.getPage() != PAGE_MODULES) return;
        var upgrades = menu.getUpgradeSlots();
        var modules = menu.getModuleSlots();
        graphics.drawString(font, Component.translatable("gui.cc_polyglot.turtle.upgrades", filled(TurtleMenu.UPGRADE_SLOTS, upgrades), upgrades), SLOTS_X, UPGRADES_LABEL_Y, LABEL_COLOUR, false);
        graphics.drawString(font, Component.translatable("gui.cc_polyglot.turtle.modules", filled(TurtleMenu.MODULE_SLOTS, modules), modules), SLOTS_X, MODULES_LABEL_Y, LABEL_COLOUR, false);
    }

    private int filled(int first, int count) {
        var filled = 0;
        for (var slot = 0; slot < count; slot++) {
            if (menu.getSlot(first + slot).hasItem()) filled++;
        }
        return filled;
    }

    private void renderBurner(GuiGraphics graphics) {
        // The flame as a furnace draws it, shrinking from the top as it burns, over its shadow.
        var flameX = leftPos + FLAME_X + menu.getGrowth();
        var flameY = topPos + FLAME_Y;
        graphics.blitSprite(FURNACE_SHADOW, FURNACE_SIZE, FURNACE_SIZE, FURNACE_FLAME_U, FURNACE_FLAME_V, flameX, flameY, FLAME_SIZE, FLAME_SIZE);
        var flame = menu.isFed() ? 1 : menu.getFlame();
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
                    leftPos + ENERGY_X + menu.getGrowth(), topPos + ENERGY_Y + ENERGY_HEIGHT - height, ENERGY_WIDTH, height
                );
            }
        }
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderTooltip(graphics, mouseX, mouseY);
        if (!menu.getCarried().isEmpty() || hoveredSlot != null && hoveredSlot.hasItem()) return;

        List<Component> lines = new ArrayList<>();
        var growth = menu.getGrowth();
        if (isHovering(ENERGY_X + growth - 1, ENERGY_Y - 1, ENERGY_WIDTH + 2, ENERGY_HEIGHT + 2, mouseX, mouseY)) {
            var format = NumberFormat.getIntegerInstance(Locale.ROOT);
            lines.add(Component.translatable("gui.cc_polyglot.turtle.energy", format.format(menu.getEnergy()), format.format(menu.getEnergyCapacity())));
        } else if (isHovering(FLAME_X + growth, FLAME_Y, FLAME_SIZE, FLAME_SIZE, mouseX, mouseY)) {
            var fed = menu.isFed();
            var flame = menu.getFlame();
            if (fed) {
                lines.add(Component.translatable("gui.cc_polyglot.turtle.flame.fed"));
            } else if (flame > 0) {
                lines.add(Component.translatable("gui.cc_polyglot.turtle.flame.burning", Mth.ceil(flame * 100)));
            } else {
                lines.add(Component.translatable("gui.cc_polyglot.turtle.flame.out"));
            }
            if ((fed || flame > 0) && menu.getEnergy() >= menu.getEnergyCapacity()) {
                lines.add(Component.translatable("gui.cc_polyglot.turtle.flame.paused"));
            }
        }
        if (!lines.isEmpty()) graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
    }

    private Minecraft minecraft() {
        return Nullability.assertNonNull(minecraft);
    }
}

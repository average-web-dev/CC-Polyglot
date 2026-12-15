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
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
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

    private static final ResourceLocation PAGE_TERMINAL_ICON = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "buttons/page_terminal");
    private static final ResourceLocation PAGE_MODULES_ICON = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "buttons/page_modules");
    private static final int TAB_WIDTH = 17;
    private static final int TAB_HEIGHT = 20;
    private static final int TAB_GAP = 2;
    /** How far a tab whose page is not shown stays back from the frame. */
    private static final int TAB_RECESS = 3;
    private static final int ICON_SIZE = 12;

    // The panel's colour inside the terminal's frame on the modules page, as the texture's panel around it.
    private static final int PANEL_NORMAL = 0xFFC5C5C5;
    private static final int PANEL_ADVANCED = 0xFFC7C86E;
    private static final int LABEL_COLOUR = 0xFF404040;
    // An empty slot's box in the texture: the turtle inventory's first slot.
    private static final int SLOT_U = TURTLE_START_X - AbstractComputerMenu.SIDEBAR_WIDTH;
    private static final int SLOT_V = PLAYER_START_Y;
    private static final int SLOT_SIZE = 18;

    private static final int TEX_WIDTH = 282;
    private static final int TEX_HEIGHT = 217;

    private static final int FULL_TEX_SIZE = 512;

    public TurtleScreen(TurtleMenu container, Inventory player, Component title) {
        super(container, player, title, BORDER);

        imageWidth = TEX_WIDTH + AbstractComputerMenu.SIDEBAR_WIDTH;
        imageHeight = TEX_HEIGHT;
    }

    @Override
    protected void init() {
        super.init();

        var y = topPos + sidebarYOffset + ComputerSidebar.HEIGHT + TAB_GAP;
        addRenderableWidget(new PageTab(leftPos, y, PAGE_TERMINAL, PAGE_TERMINAL_ICON, Component.translatable("gui.cc_polyglot.turtle.page.terminal")));
        addRenderableWidget(new PageTab(leftPos, y + TAB_HEIGHT + TAB_GAP, PAGE_MODULES, PAGE_MODULES_ICON, Component.translatable("gui.cc_polyglot.turtle.page.modules")));
        showPage(menu.getPage());
    }

    /**
     * Show a page, telling the server, which shows the module and upgrade slots only while their page is up. The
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
        // A tab takes the focus when clicked: give it back to the terminal, or to nothing on the modules page.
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
        if (menu.getPage() == PAGE_MODULES) renderModulesPage(graphics, texture, advanced);

        // Render sidebar
        graphics.blitSprite(
            Nullability.assertNonNull(GuiSprites.getComputerTextures(family).sidebar()),
            leftPos, topPos + sidebarYOffset, AbstractComputerMenu.SIDEBAR_WIDTH, ComputerSidebar.HEIGHT
        );
    }

    private void renderModulesPage(GuiGraphics graphics, ResourceLocation texture, boolean advanced) {
        graphics.fill(leftPos + PAGE_X, topPos + PAGE_Y, leftPos + PAGE_X + PAGE_WIDTH, topPos + PAGE_Y + PAGE_HEIGHT, advanced ? PANEL_ADVANCED : PANEL_NORMAL);
        for (var slot = 0; slot < menu.getUpgradeSlots(); slot++) renderSlotBox(graphics, texture, slot, UPGRADES_Y);
        for (var slot = 0; slot < menu.getModuleSlots(); slot++) renderSlotBox(graphics, texture, slot, MODULES_Y);
    }

    private void renderSlotBox(GuiGraphics graphics, ResourceLocation texture, int slot, int top) {
        graphics.blit(
            texture, leftPos + TurtleMenu.slotX(slot) - 1, topPos + TurtleMenu.slotY(top, slot) - 1, 0,
            SLOT_U, SLOT_V, SLOT_SIZE, SLOT_SIZE, FULL_TEX_SIZE, FULL_TEX_SIZE
        );
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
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
        var flameX = leftPos + FLAME_X;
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

    /**
     * A tab on the sidebar that switches the page in the terminal's place. The shown page's tab joins the frame, the
     * others stay back and are darker.
     */
    private final class PageTab extends AbstractButton {
        private final int page;
        private final ResourceLocation icon;

        PageTab(int x, int y, int page, ResourceLocation icon, Component name) {
            super(x, y, TAB_WIDTH, TAB_HEIGHT, name);
            this.page = page;
            this.icon = icon;
            setTooltip(Tooltip.create(name));
        }

        @Override
        public void onPress() {
            showPage(page);
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
            var shown = menu.getPage() == page;
            var recess = shown ? 0 : TAB_RECESS;
            var shade = shown ? 1.0f : isHovered() ? 0.85f : 0.7f;

            // The sidebar's sprite has no right border, so it scales only at its own width: a recessed tab is drawn
            // whole, moved right, and cut off where the frame starts.
            graphics.enableScissor(getX(), getY(), getX() + TAB_WIDTH, getY() + TAB_HEIGHT);
            graphics.setColor(shade, shade, shade, 1.0f);
            graphics.blitSprite(
                Nullability.assertNonNull(GuiSprites.getComputerTextures(family).sidebar()),
                getX() + recess, getY(), TAB_WIDTH, TAB_HEIGHT
            );
            graphics.blitSprite(icon, getX() + recess + (TAB_WIDTH - recess - ICON_SIZE) / 2 + 1, getY() + (TAB_HEIGHT - ICON_SIZE) / 2, ICON_SIZE, ICON_SIZE);
            graphics.setColor(1.0f, 1.0f, 1.0f, 1.0f);
            graphics.disableScissor();
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}

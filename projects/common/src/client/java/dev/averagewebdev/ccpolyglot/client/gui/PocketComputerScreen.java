// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.gui;

import dev.averagewebdev.ccpolyglot.client.gui.widgets.ComputerSidebar;
import dev.averagewebdev.ccpolyglot.client.gui.widgets.PageTab;
import dev.averagewebdev.ccpolyglot.client.gui.widgets.TerminalWidget;
import dev.averagewebdev.ccpolyglot.core.util.Nullability;
import dev.averagewebdev.ccpolyglot.shared.computer.inventory.AbstractComputerMenu;
import dev.averagewebdev.ccpolyglot.shared.pocket.inventory.PocketComputerMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.jspecify.annotations.Nullable;

import static dev.averagewebdev.ccpolyglot.client.render.ComputerBorderRenderer.BORDER;
import static dev.averagewebdev.ccpolyglot.shared.pocket.inventory.PocketComputerMenu.*;

/**
 * The screen of a pocket computer in the main hand: the terminal, or the page of its upgrades and modules or of its
 * crafting grid, each with the player's inventory, in the terminal's frame. The screen is as large as the largest, so
 * it does not move when the page changes.
 */
public final class PocketComputerScreen extends AbstractComputerScreen<PocketComputerMenu> {
    // The panel's colour inside the frame on the modules page, as the turtle's screen has it.
    private static final int PANEL_NORMAL = 0xFFC5C5C5;
    private static final int PANEL_ADVANCED = 0xFFC7C86E;
    private static final int PANEL_NETHERITE = 0xFF5E5660;
    private static final int LABEL_COLOUR = 0xFF404040;
    // An empty slot's box as vanilla's containers draw it.
    private static final int SLOT_SIZE = 18;
    private static final int SLOT_SHADOW = 0xFF373737;
    private static final int SLOT_LIGHT = 0xFFFFFFFF;
    private static final int SLOT_INSIDE = 0xFF8B8B8B;
    private static final int ARROW_COLOUR = 0xFF8B8B8B;
    private static final int ARROW_SHAFT = 6;

    private @Nullable PageTab craftingTab;

    public PocketComputerScreen(PocketComputerMenu container, Inventory player, Component title) {
        super(container, player, title, BORDER);

        imageWidth = Math.max(TerminalWidget.getWidth(terminalData.getWidth()), PAGE_WIDTH) + BORDER * 2 + AbstractComputerMenu.SIDEBAR_WIDTH;
        imageHeight = Math.max(TerminalWidget.getHeight(terminalData.getHeight()), PAGE_HEIGHT) + BORDER * 2;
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
     * Show a page, telling the server, which shows the slots only while their page is up. The hidden terminal loses
     * the focus, which lets go of held keys and buttons; the computer runs on meanwhile.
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
        return new TerminalWidget(terminalData, computerInput, computerActions, leftPos + PAGE_X, topPos + PAGE_Y);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTicks, int mouseX, int mouseY) {
        var textures = GuiSprites.getComputerTextures(family, menu.getTier());
        var x = leftPos + PAGE_X;
        var y = topPos + PAGE_Y;
        if (menu.getPage() != PAGE_TERMINAL) {
            graphics.blitSprite(textures.border(), x - BORDER, y - BORDER, PAGE_WIDTH + BORDER * 2, PAGE_HEIGHT + BORDER * 2);
            graphics.fill(x, y, x + PAGE_WIDTH, y + PAGE_HEIGHT, switch (menu.getTier()) {
                case BASIC -> PANEL_NORMAL;
                case ADVANCED -> PANEL_ADVANCED;
                case NETHERITE -> PANEL_NETHERITE;
            });
            for (var slot : menu.slots) {
                if (slot.isActive()) slotBox(graphics, leftPos + slot.x - 1, topPos + slot.y - 1);
            }
            if (menu.getPage() == PAGE_CRAFTING) arrow(graphics, leftPos + ARROW_X, topPos + ARROW_Y + ARROW_HEIGHT / 2);
        } else {
            var terminal = getTerminal();
            graphics.blitSprite(textures.border(), x - BORDER, y - BORDER, terminal.getWidth() + BORDER * 2, terminal.getHeight() + BORDER * 2);
        }

        graphics.blitSprite(
            Nullability.assertNonNull(textures.sidebar()),
            leftPos, topPos + sidebarYOffset, AbstractComputerMenu.SIDEBAR_WIDTH, ComputerSidebar.HEIGHT
        );
    }

    private static void arrow(GuiGraphics graphics, int x, int middle) {
        var head = ARROW_HEIGHT / 2 + 1;
        graphics.fill(x, middle - ARROW_SHAFT / 2, x + ARROW_WIDTH - head, middle + ARROW_SHAFT / 2, ARROW_COLOUR);
        for (var i = 0; i < head; i++) {
            graphics.fill(x + ARROW_WIDTH - head + i, middle - (head - 1 - i), x + ARROW_WIDTH - head + i + 1, middle + (head - i), ARROW_COLOUR);
        }
    }

    private static void slotBox(GuiGraphics graphics, int x, int y) {
        graphics.fill(x, y, x + SLOT_SIZE - 1, y + 1, SLOT_SHADOW);
        graphics.fill(x, y + 1, x + 1, y + SLOT_SIZE - 1, SLOT_SHADOW);
        graphics.fill(x + 1, y + SLOT_SIZE - 1, x + SLOT_SIZE, y + SLOT_SIZE, SLOT_LIGHT);
        graphics.fill(x + SLOT_SIZE - 1, y + 1, x + SLOT_SIZE, y + SLOT_SIZE - 1, SLOT_LIGHT);
        graphics.fill(x + 1, y + 1, x + SLOT_SIZE - 1, y + SLOT_SIZE - 1, SLOT_INSIDE);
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
        graphics.drawString(font, Component.translatable("gui.cc_polyglot.turtle.upgrades", filled(UPGRADE_SLOTS, upgrades), upgrades), SLOTS_X, UPGRADES_LABEL_Y, LABEL_COLOUR, false);
        graphics.drawString(font, Component.translatable("gui.cc_polyglot.turtle.modules", filled(MODULE_SLOTS, modules), modules), SLOTS_X, MODULES_LABEL_Y, LABEL_COLOUR, false);
    }

    private int filled(int first, int count) {
        var filled = 0;
        for (var slot = 0; slot < count; slot++) {
            if (menu.getSlot(first + slot).hasItem()) filled++;
        }
        return filled;
    }

    private Minecraft minecraft() {
        return Nullability.assertNonNull(minecraft);
    }
}

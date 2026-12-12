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
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

import static dev.averagewebdev.ccpolyglot.shared.turtle.inventory.TurtleMenu.*;

/**
 * The GUI for turtles.
 */
public class TurtleScreen extends AbstractComputerScreen<TurtleMenu> {
    private static final Identifier BACKGROUND_NORMAL = Identifier.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "textures/gui/turtle_normal.png");
    private static final Identifier BACKGROUND_ADVANCED = Identifier.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "textures/gui/turtle_advanced.png");

    private static final Identifier SELECTED_NORMAL = Identifier.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "turtle_normal_selected_slot");
    private static final Identifier SELECTED_ADVANCED = Identifier.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "turtle_advanced_selected_slot");

    private static final int TEX_WIDTH = 278;
    private static final int TEX_HEIGHT = 217;

    private static final int FULL_TEX_SIZE = 512;

    public TurtleScreen(TurtleMenu container, Inventory player, Component title) {
        super(container, player, title, BORDER, TEX_WIDTH + AbstractComputerMenu.SIDEBAR_WIDTH, TEX_HEIGHT);
    }

    @Override
    protected TerminalWidget createTerminal() {
        return new TerminalWidget(
            terminalData, computerInput, computerActions,
            leftPos + BORDER + AbstractComputerMenu.SIDEBAR_WIDTH, topPos + BORDER
        );
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTicks) {
        super.extractBackground(graphics, mouseX, mouseY, partialTicks);
        var advanced = family == ComputerFamily.ADVANCED;
        graphics.blit(
            RenderPipelines.GUI_TEXTURED, advanced ? BACKGROUND_ADVANCED : BACKGROUND_NORMAL,
            leftPos + AbstractComputerMenu.SIDEBAR_WIDTH, topPos, 0, 0,
            TEX_WIDTH, TEX_HEIGHT, FULL_TEX_SIZE, FULL_TEX_SIZE
        );

        // Render selected slot
        var slot = getMenu().getSelectedSlot();
        if (slot >= 0) {
            var slotX = slot % 4;
            var slotY = slot / 4;
            graphics.blitSprite(
                RenderPipelines.GUI_TEXTURED, advanced ? SELECTED_ADVANCED : SELECTED_NORMAL,
                leftPos + TURTLE_START_X - 2 + slotX * 18, topPos + PLAYER_START_Y - 2 + slotY * 18, 22, 22
            );
        }

        // Render sidebar
        graphics.blitSprite(
            RenderPipelines.GUI_TEXTURED, Nullability.assertNonNull(GuiSprites.getComputerTextures(family).sidebar()),
            leftPos, topPos + sidebarYOffset, AbstractComputerMenu.SIDEBAR_WIDTH, ComputerSidebar.HEIGHT
        );
    }
}

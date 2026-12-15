// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.gui.widgets;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.client.gui.GuiSprites;
import dev.averagewebdev.ccpolyglot.core.util.Nullability;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerFamily;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.function.BooleanSupplier;

/**
 * A tab below a computer screen's sidebar that switches the page in the terminal's place. The shown page's tab joins
 * the frame, the others stay back and are darker.
 */
public final class PageTab extends AbstractButton {
    public static final ResourceLocation TERMINAL_ICON = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "buttons/page_terminal");
    public static final ResourceLocation MODULES_ICON = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "buttons/page_modules");
    public static final ResourceLocation CRAFTING_ICON = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "buttons/page_crafting");
    public static final int WIDTH = 17;
    public static final int HEIGHT = 20;
    public static final int GAP = 2;
    /** How far a tab whose page is not shown stays back from the frame. */
    private static final int RECESS = 3;
    private static final int ICON_SIZE = 12;

    private final ComputerFamily family;
    private final ResourceLocation icon;
    private final BooleanSupplier shown;
    private final Runnable show;

    public PageTab(int x, int y, ComputerFamily family, ResourceLocation icon, Component name, BooleanSupplier shown, Runnable show) {
        super(x, y, WIDTH, HEIGHT, name);
        this.family = family;
        this.icon = icon;
        this.shown = shown;
        this.show = show;
        setTooltip(Tooltip.create(name));
    }

    @Override
    public void onPress() {
        show.run();
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        var shown = this.shown.getAsBoolean();
        var recess = shown ? 0 : RECESS;
        var shade = shown ? 1.0f : isHovered() ? 0.85f : 0.7f;

        // The sidebar's sprite has no right border, so it scales only at its own width: a recessed tab is drawn whole,
        // moved right, and cut off where the frame starts.
        graphics.enableScissor(getX(), getY(), getX() + WIDTH, getY() + HEIGHT);
        graphics.setColor(shade, shade, shade, 1.0f);
        graphics.blitSprite(Nullability.assertNonNull(GuiSprites.getComputerTextures(family).sidebar()), getX() + recess, getY(), WIDTH, HEIGHT);
        graphics.blitSprite(icon, getX() + recess + (WIDTH - recess - ICON_SIZE) / 2 + 1, getY() + (HEIGHT - ICON_SIZE) / 2, ICON_SIZE, ICON_SIZE);
        graphics.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        graphics.disableScissor();
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}

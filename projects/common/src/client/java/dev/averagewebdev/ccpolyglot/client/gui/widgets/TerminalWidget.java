// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.client.gui.widgets;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.averagewebdev.ccpolyglot.client.gui.ClientComputerActions;
import dev.averagewebdev.ccpolyglot.client.gui.ClientComputerInput;
import dev.averagewebdev.ccpolyglot.client.gui.ComposedChars;
import dev.averagewebdev.ccpolyglot.client.gui.LayoutKeys;
import dev.averagewebdev.ccpolyglot.client.render.text.FixedWidthFontRenderer;
import dev.averagewebdev.ccpolyglot.client.render.text.TerminalPixels;
import dev.averagewebdev.ccpolyglot.core.input.UserComputerInput;
import dev.averagewebdev.ccpolyglot.core.terminal.Terminal;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.LightCoordsUtil;
import org.joml.Matrix3x2f;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import static dev.averagewebdev.ccpolyglot.client.render.ComputerBorderRenderer.MARGIN;
import static dev.averagewebdev.ccpolyglot.client.render.text.FixedWidthFontRenderer.FONT_HEIGHT;
import static dev.averagewebdev.ccpolyglot.client.render.text.FixedWidthFontRenderer.FONT_WIDTH;

/**
 * A widget which renders a computer terminal and handles input events (keyboard, mouse, clipboard) and computer
 * shortcuts (terminate/shutdown/reboot).
 *
 * @see ClientComputerInput The input handler typically used with this class.
 */
public class TerminalWidget extends AbstractWidget {
    private static final Component DESCRIPTION = Component.translatable("gui.cc_polyglot.terminal");

    private static final float HOLD_TIME = 0.5f;
    private static final float KEY_SUPPRESS_DELAY = 0.2f;

    private final Terminal terminal;
    private final UserComputerInput computerInput;
    private final ClientComputerActions computerActions;
    private final LayoutKeys layoutKeys = new LayoutKeys();
    private final ComposedChars composedChars = new ComposedChars();

    // The positions of the actual terminal
    private final int innerX;
    private final int innerY;
    private final int innerWidth;
    private final int innerHeight;

    private float rebootTimer = -1;
    private float shutdownTimer = -1;
    /** The middle button pasted: its release and drags are not sent to the computer. */
    private boolean middlePasted;
    /** Where the mouse is over the terminal (pixels), sent as a move on the next tick; -1 when it is outside. */
    private int hoverX = -1, hoverY = -1;

    public TerminalWidget(Terminal terminal, UserComputerInput computerInput, ClientComputerActions computerActions, int x, int y) {
        super(x, y, terminal.getWidth() * FONT_WIDTH + MARGIN * 2, terminal.getHeight() * FONT_HEIGHT + MARGIN * 2, DESCRIPTION);

        this.terminal = terminal;
        this.computerInput = computerInput;
        this.computerActions = computerActions;

        innerX = x + MARGIN;
        innerY = y + MARGIN;
        innerWidth = terminal.getWidth() * FONT_WIDTH;
        innerHeight = terminal.getHeight() * FONT_HEIGHT;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        var typed = composedChars.typed(event.codepoint(), heldModifiers());
        computerInput.codepointTyped(typed.codepoint(), typed.text());
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        var key = event.key();
        var modifiers = event.modifiers();
        if (key == GLFW.GLFW_KEY_ESCAPE) return false;
        composedChars.pressed(key, event.scancode());
        // Paste as terminals do (Ctrl+Shift+V, Shift+Insert): a plain Ctrl+V is a key for the program.
        if (isPasteShortcut(key, modifiers)) {
            paste();
            return true;
        }

        var sent = layoutKeys.press(key, event.scancode(), modifiers);
        if ((modifiers & GLFW.GLFW_MOD_CONTROL) != 0) {
            switch (sent) {
                case GLFW.GLFW_KEY_S -> {
                    if (shutdownTimer < 0) shutdownTimer = 0;
                }
                case GLFW.GLFW_KEY_R -> {
                    if (rebootTimer < 0) rebootTimer = 0;
                }
            }
        }

        if (key >= 0 && rebootTimer < KEY_SUPPRESS_DELAY && shutdownTimer < KEY_SUPPRESS_DELAY) {
            computerInput.keyDown(sent);
        }

        return true;
    }

    private static boolean isPasteShortcut(int key, int modifiers) {
        var mods = modifiers & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SHIFT | GLFW.GLFW_MOD_ALT | GLFW.GLFW_MOD_SUPER);
        return (key == GLFW.GLFW_KEY_V && mods == (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SHIFT))
            || (key == GLFW.GLFW_KEY_INSERT && mods == GLFW.GLFW_MOD_SHIFT);
    }

    /** The modifiers held now: a character event does not carry them. */
    private static int heldModifiers() {
        var minecraft = Minecraft.getInstance();
        var modifiers = 0;
        if (minecraft.hasShiftDown()) modifiers |= GLFW.GLFW_MOD_SHIFT;
        if (minecraft.hasControlDown()) modifiers |= GLFW.GLFW_MOD_CONTROL;
        if (minecraft.hasAltDown()) modifiers |= GLFW.GLFW_MOD_ALT;
        return modifiers;
    }

    private void paste() {
        computerInput.paste(Minecraft.getInstance().keyboardHandler.getClipboard());
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        composedChars.released(event.key());
        var sent = layoutKeys.release(event.key());
        computerInput.keyUp(sent);

        switch (sent) {
            case GLFW.GLFW_KEY_R -> rebootTimer = -1;
            case GLFW.GLFW_KEY_S -> shutdownTimer = -1;
            case GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_KEY_RIGHT_CONTROL ->
                rebootTimer = shutdownTimer = -1;
        }

        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!inTermRegion(event.x(), event.y())) return false;

        // The middle button pastes, as in a terminal; if a program asked for the mouse, only together with Shift.
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_MIDDLE && (!terminal.getMouseReporting() || event.hasShiftDown())) {
            middlePasted = true;
            paste();
            return true;
        }

        computerInput.mouseClick(event.button() + 1, pixelX(event.x()), pixelY(event.y()));

        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_MIDDLE && middlePasted) {
            middlePasted = false;
            return true;
        }
        // A release outside the terminal still ends the press (clamped to its edge), or the next motion would drag.
        if (!active || !visible) return false;

        computerInput.mouseUp(event.button() + 1, pixelX(event.x()), pixelY(event.y()));

        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double v2, double v3) {
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_MIDDLE && middlePasted) return true;
        if (!inTermRegion(event.x(), event.y())) return false;

        computerInput.mouseDrag(event.button() + 1, pixelX(event.x()), pixelY(event.y()));
        return true;
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        if (inTermRegion(mouseX, mouseY)) {
            hoverX = pixelX(mouseX);
            hoverY = pixelY(mouseY);
        } else {
            hoverX = hoverY = -1;
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
        if (!inTermRegion(mouseX, mouseY)) return false;
        if (deltaY == 0) return false;

        computerInput.mouseScroll(deltaY < 0 ? 1 : -1, pixelX(mouseX), pixelY(mouseY));

        return true;
    }

    // A GUI unit is one pixel of the terminal's framebuffer grid (FONT_WIDTH × FONT_HEIGHT per cell).
    private int pixelX(double mouseX) {
        return (int) Math.floor(mouseX - innerX);
    }

    private int pixelY(double mouseY) {
        return (int) Math.floor(mouseY - innerY);
    }

    /** Whether a mouse button is held, so the mouse drags rather than moves. */
    public static boolean anyButtonDown() {
        var window = Minecraft.getInstance().getWindow().handle();
        for (var button = GLFW.GLFW_MOUSE_BUTTON_1; button <= GLFW.GLFW_MOUSE_BUTTON_3; button++) {
            if (GLFW.glfwGetMouseButton(window, button) == GLFW.GLFW_PRESS) return true;
        }
        return false;
    }

    private boolean inTermRegion(double mouseX, double mouseY) {
        return active && visible && mouseX >= innerX && mouseY >= innerY && mouseX < innerX + innerWidth && mouseY < innerY + innerHeight;
    }

    public void update() {
        // At most one move per tick, only while the program asked for every motion (mode 1003). A held button
        // reports drags instead; UserComputerInput drops a move to the same pixel.
        if (hoverX >= 0 && terminal.getMouseMotion() && !anyButtonDown()) computerInput.mouseMove(hoverX, hoverY);

        if (shutdownTimer >= 0 && shutdownTimer < HOLD_TIME && (shutdownTimer += 0.05f) > HOLD_TIME) {
            computerActions.shutdown();
        }

        if (rebootTimer >= 0 && rebootTimer < HOLD_TIME && (rebootTimer += 0.05f) > HOLD_TIME) {
            computerActions.reboot();
        }
    }

    @Override
    public void setFocused(boolean focused) {
        super.setFocused(focused);

        if (!focused) {
            computerInput.releaseInputs();
            layoutKeys.clear();
            composedChars.clear();
            shutdownTimer = rebootTimer = -1;
        }
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTicks) {
        if (!visible) return;

        var scissor = graphics.scissorStack.peek();
        var terminalPose = new Matrix3x2f(graphics.pose());
        var terminalTextures = TextureSetup.singleTextureWithLightmap(
            graphics.minecraft.getTextureManager().getTexture(FixedWidthFontRenderer.FONT).getTextureView(),
            RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST)
        );

        // A framebuffer's pixels (#91) are a texture of their own, drawn instead of the text.
        var pixels = TerminalPixels.prepare(terminal);
        if (pixels != null) {
            var bounds = maybeIntersect(scissor, new ScreenRectangle(getX(), getY(), getWidth(), getHeight()).transformMaxBounds(graphics.pose()));
            graphics.guiRenderState.addGuiElement(new TerminalMarginRenderState(
                innerX, innerY, pixels.width(), pixels.height(), pixels.marginColour(), terminalPose, terminalTextures, bounds, scissor
            ));
            graphics.guiRenderState.addGuiElement(new TerminalPixelsRenderState(
                innerX, innerY, pixels.width(), pixels.height(), terminalPose,
                TextureSetup.singleTextureWithLightmap(
                    graphics.minecraft.getTextureManager().getTexture(pixels.texture()).getTextureView(),
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST)
                ),
                bounds, scissor
            ));
            return;
        }

        graphics.guiRenderState.addGuiElement(new TerminalBackgroundRenderState(
            innerX, innerY, terminal, terminalPose, terminalTextures,
            maybeIntersect(scissor, new ScreenRectangle(
                innerX, innerY, terminal.getWidth() * FONT_WIDTH, terminal.getHeight() * FONT_HEIGHT).transformMaxBounds(graphics.pose())
            ),
            scissor
        ));

        graphics.guiRenderState.addGuiElement(new TerminalTextRenderState(
            innerX, innerY, terminal, terminalPose, terminalTextures,
            maybeIntersect(scissor, new ScreenRectangle(getX(), getY(), getWidth(), getHeight()).transformMaxBounds(graphics.pose())),
            scissor
        ));
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, getMessage());
    }

    public static int getWidth(int termWidth) {
        return termWidth * FONT_WIDTH + MARGIN * 2;
    }

    public static int getHeight(int termHeight) {
        return termHeight * FONT_HEIGHT + MARGIN * 2;
    }

    private static @Nullable ScreenRectangle maybeIntersect(@Nullable ScreenRectangle scissor, ScreenRectangle bounds) {
        return scissor == null ? bounds : bounds.intersection(scissor);
    }

    private record TerminalBackgroundRenderState(
        int x, int y, Terminal terminal,
        Matrix3x2f pose,
        TextureSetup textureSetup,
        @Nullable ScreenRectangle bounds,
        @Nullable ScreenRectangle scissorArea
    ) implements GuiElementRenderState {
        @Override
        public void buildVertices(VertexConsumer buffer) {
            FixedWidthFontRenderer.drawTerminalBackground(new Matrix4f().mul(pose), buffer, x, y, terminal, MARGIN, MARGIN, MARGIN, MARGIN);
        }

        @Override
        public RenderPipeline pipeline() {
            return RenderPipelines.TEXT;
        }
    }

    /** The margins around a framebuffer's pixels, in its colour 0 (the usual background of a canvas). */
    private record TerminalMarginRenderState(
        int x, int y, int width, int height, int colour, Matrix3x2f pose, TextureSetup textureSetup,
        @Nullable ScreenRectangle bounds, @Nullable ScreenRectangle scissorArea
    ) implements GuiElementRenderState {
        @Override
        public void buildVertices(VertexConsumer buffer) {
            var transform = new Matrix4f().mul(pose);
            var light = LightCoordsUtil.FULL_BRIGHT;
            FixedWidthFontRenderer.drawQuad(transform, buffer, x - MARGIN, y - MARGIN, 0, width + MARGIN * 2, MARGIN, colour, light);
            FixedWidthFontRenderer.drawQuad(transform, buffer, x - MARGIN, y + height, 0, width + MARGIN * 2, MARGIN, colour, light);
            FixedWidthFontRenderer.drawQuad(transform, buffer, x - MARGIN, y, 0, MARGIN, height, colour, light);
            FixedWidthFontRenderer.drawQuad(transform, buffer, x + width, y, 0, MARGIN, height, colour, light);
        }

        @Override
        public RenderPipeline pipeline() {
            return RenderPipelines.TEXT;
        }
    }

    /** A framebuffer's pixels: their whole texture as one quad. */
    private record TerminalPixelsRenderState(
        int x, int y, int width, int height, Matrix3x2f pose, TextureSetup textureSetup,
        @Nullable ScreenRectangle bounds, @Nullable ScreenRectangle scissorArea
    ) implements GuiElementRenderState {
        @Override
        public void buildVertices(VertexConsumer buffer) {
            FixedWidthFontRenderer.drawTexture(new Matrix4f().mul(pose), buffer, x, y, width, height, LightCoordsUtil.FULL_BRIGHT);
        }

        @Override
        public RenderPipeline pipeline() {
            return RenderPipelines.TEXT;
        }
    }

    private record TerminalTextRenderState(
        int x, int y, Terminal terminal, Matrix3x2f pose, TextureSetup textureSetup,
        @Nullable ScreenRectangle bounds, @Nullable ScreenRectangle scissorArea
    ) implements GuiElementRenderState {
        @Override
        public void buildVertices(VertexConsumer buffer) {
            var transform = new Matrix4f().mul(pose);
            FixedWidthFontRenderer.drawTerminalForeground(transform, buffer, x, y, terminal);
            FixedWidthFontRenderer.drawCursor(transform, buffer, x, y, terminal);

            // The GUI renderer requires that the buffer is non-empty. Add a zero-size vertex so we always have something.
            for (var i = 0; i < 4; i++) {
                buffer.addVertex(0, 0, 0).setColor(0x00ffffff).setUv(0, 0).setLight(LightCoordsUtil.FULL_BRIGHT);
            }
        }

        @Override
        public RenderPipeline pipeline() {
            return RenderPipelines.TEXT;
        }
    }
}

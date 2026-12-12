// SPDX-FileCopyrightText: 2021 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.gui;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.averagewebdev.ccpolyglot.client.gui.widgets.TerminalWidget;
import dev.averagewebdev.ccpolyglot.client.render.CustomLecternRenderer;
import dev.averagewebdev.ccpolyglot.shared.lectern.PocketComputerLecternMenu;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.joml.Matrix4f;
import org.joml.Vector2i;
import org.joml.Vector2ic;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.util.Objects;

import static dev.averagewebdev.ccpolyglot.client.render.text.FixedWidthFontRenderer.FONT_HEIGHT;
import static dev.averagewebdev.ccpolyglot.client.render.text.FixedWidthFontRenderer.FONT_WIDTH;

/**
 * The screen for computers on lecterns.
 * <p>
 * This extends {@link NoTermComputerScreen}, but with support for interacting with the lectern's pocket computer.
 */
public final class PocketComputerLecternScreen extends NoTermComputerScreen<PocketComputerLecternMenu> {
    public PocketComputerLecternScreen(PocketComputerLecternMenu menu, Inventory player, Component title) {
        super(menu, player, title);
    }

    @Override
<<<<<<< HEAD
    protected void tickInput() {
        // The crosshair is the pointer: its position is sent as a move once a tick while the program asked for every
        // motion (mode 1003); UserComputerInput drops a move to the same pixel.
        if (!getMenu().getTerminal().getMouseMotion() || TerminalWidget.anyButtonDown()) return;
        var position = getMousePosition();
        if (position != null) computerInput.mouseMove(position.x(), position.y());
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        var position = getMousePosition();
        if (position != null) {
            computerInput.mouseClick(button + 1, position.x(), position.y());
=======
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        var position = getMousePosition();
        if (position != null) {
            computerInput.mouseClick(event.button() + 1, position.x() + 1, position.y() + 1);
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
            return true;
        }

        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        var position = getMousePosition();
        if (position != null) {
<<<<<<< HEAD
            computerInput.mouseDrag(button + 1, position.x(), position.y());
=======
            computerInput.mouseDrag(event.button() + 1, position.x() + 1, position.y() + 1);
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
            return true;
        }

        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        var position = getMousePosition();
        if (position != null) {
<<<<<<< HEAD
            computerInput.mouseUp(button + 1, position.x(), position.y());
=======
            computerInput.mouseUp(event.button() + 1, position.x() + 1, position.y() + 1);
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
            return true;
        }
        // Released away from the terminal: still end the press there, or the next motion would drag.
        computerInput.mouseUp(button + 1);

        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
        var position = getMousePosition();
        if (position != null && deltaY != 0) {
            computerInput.mouseScroll(deltaY < 0 ? 1 : -1, position.x(), position.y());
            return true;
        }

        return super.mouseScrolled(mouseX, mouseY, deltaX, deltaY);
    }

    /**
     * Get the position of the mouse on the pocket terminal computer.
     *
     * @return The position in pixels of the terminal (starting at 0), or {@code null} if the mouse is out-of-bounds.
     */
    private @Nullable Vector2ic getMousePosition() {
        var minecraft = Objects.requireNonNull(this.minecraft);
        if (minecraft.level == null || minecraft.player == null || minecraft.hitResult == null) return null;

        var lecternPos = getMenu().lectern();
        var terminal = getMenu().getTerminal();

        // First ensure we're looking at the lectern block.
        if (minecraft.hitResult.getType() != HitResult.Type.BLOCK || !((BlockHitResult) minecraft.hitResult).getBlockPos().equals(lecternPos)) {
            return null;
        }

        // Build the same pose stack that we use for rendering pocket computers.
        var poseStack = new PoseStack();
        CustomLecternRenderer.applyLecternTransform(poseStack, minecraft.level.getBlockState(lecternPos));
        CustomLecternRenderer.applyPocketComputerTerminalTransform(poseStack);
        CustomLecternRenderer.applyScaledPocketComputerTerminalTransform(poseStack, terminal);

        // Then take the inverse matrix, and use it to map the player's position and look vector to terminal space.
        var inverseTransform = poseStack.last().pose().invert(new Matrix4f());
        var startPosition = minecraft.player.getEyePosition();
        var transformedStartPosition = inverseTransform.transformPosition(
            (float) (startPosition.x() - lecternPos.getX()),
            (float) (startPosition.y() - lecternPos.getY()),
            (float) (startPosition.z() - lecternPos.getZ()),
            new Vector3f()
        );
        var transformedLookVector = inverseTransform.transformDirection(minecraft.player.getLookAngle().toVector3f());

        // Compute the intersection of our plane with the look vector. This is trivial, as the terminal is at
        // (0, 0, 0), with a normal of (0, 0, 1).
        if (transformedLookVector.z() == 0) return null;
        var intersection = transformedStartPosition.add(
            transformedLookVector.mul(-transformedStartPosition.z() / transformedLookVector.z())
        );

        // Then map back to pixels of the terminal (one font unit each), and check we're still in bounds.
        var positionX = (int) Math.floor(intersection.x());
        var positionY = (int) Math.floor(intersection.y());
        return positionX >= 0 && positionX < terminal.getWidth() * FONT_WIDTH
            && positionY >= 0 && positionY < terminal.getHeight() * FONT_HEIGHT
            ? new Vector2i(positionX, positionY)
            : null;
    }
}

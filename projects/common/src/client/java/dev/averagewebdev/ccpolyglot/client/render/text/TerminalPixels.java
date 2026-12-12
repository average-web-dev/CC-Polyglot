// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.render.text;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.averagewebdev.ccpolyglot.client.FrameInfo;
import dev.averagewebdev.ccpolyglot.core.terminal.Palette;
import dev.averagewebdev.ccpolyglot.core.terminal.Terminal;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.IdentityHashMap;

/**
 * Draws a terminal that shows pixels instead of text (#91, a program holds its framebuffer): the pixels become a
 * texture of their own, uploaded again when they change, and are drawn as one quad.
 * <p>
 * Textures are kept per terminal and released once a terminal has not been drawn for a while. Render thread only.
 */
public final class TerminalPixels {
    /** Release a terminal's texture after this many frames without drawing it. */
    private static final long UNUSED_FRAMES = 600;
    private static final int SWEEP_INTERVAL = 256;

    private static final IdentityHashMap<Terminal, Entry> textures = new IdentityHashMap<>();
    /** Ids of released textures, reused so the memoised render types do not pile up. */
    private static final ArrayDeque<Integer> freeIds = new ArrayDeque<>();
    private static int nextId;
    private static int drawsSinceSweep;

    private TerminalPixels() {
    }

    /**
     * A terminal's pixels, ready to draw.
     *
     * @param texture      The texture holding the pixels, one texel per pixel.
     * @param width        The width in pixels.
     * @param height       The height in pixels.
     * @param marginColour The colour of the margins (palette colour 0, the usual background of a canvas), ARGB.
     */
    public record Prepared(Identifier texture, int width, int height, int marginColour) {
    }

    private static final class Entry {
        final int id;
        final Identifier location;
        final RenderType renderType;
        @Nullable DynamicTexture texture;
        int width = -1, height = -1;
        int version = -1;
        long lastUsed;

        Entry(int id) {
            this.id = id;
            location = Identifier.fromNamespaceAndPath("cc_polyglot", "dynamic/terminal_pixels_" + id);
            renderType = RenderTypes.text(location);
        }
    }

    /**
     * Upload a terminal's pixels, if it shows pixels.
     *
     * @param terminal The terminal.
     * @return Its pixels' texture, size and margin colour, or {@code null} if it shows text.
     */
    public static @Nullable Prepared prepare(Terminal terminal) {
        var entry = prepareEntry(terminal);
        return entry == null ? null : new Prepared(entry.entry().location, entry.width(), entry.height(), entry.marginColour());
    }

    private record PreparedEntry(Entry entry, int width, int height, int marginColour) {
    }

    private static @Nullable PreparedEntry prepareEntry(Terminal terminal) {
        RenderSystem.assertOnRenderThread();
        PreparedEntry prepared;
        synchronized (terminal) {
            var pixels = terminal.getPixels();
            if (pixels == null) return null;
            var width = terminal.pixelWidth();
            var height = terminal.pixelHeight();
            prepared = new PreparedEntry(upload(terminal, pixels, width, height), width, height, terminal.getPalette().getRenderColours(0));
        }

        if (++drawsSinceSweep >= SWEEP_INTERVAL) {
            drawsSinceSweep = 0;
            sweep();
        }
        return prepared;
    }

    /**
     * Submit a terminal's pixels, if it shows pixels.
     *
     * @param transform The transformation into terminal space (one unit per pixel).
     * @param collector The collector to submit to.
     * @param x         The left edge of the pixels.
     * @param y         The top edge of the pixels.
     * @param terminal  The terminal.
     * @return Whether the terminal showed pixels and was submitted; otherwise draw its text.
     */
    public static boolean submit(
        PoseStack transform, SubmitNodeCollector collector,
        float x, float y, Terminal terminal,
        float topMargin, float bottomMargin, float leftMargin, float rightMargin
    ) {
        var prepared = prepareEntry(terminal);
        if (prepared == null) return false;

        var width = prepared.width();
        var height = prepared.height();
        var marginColour = prepared.marginColour();
        var light = LightCoordsUtil.FULL_BRIGHT;

        // The margins in colour 0 (black unless changed), the usual background of a canvas.
        if (topMargin > 0 || bottomMargin > 0 || leftMargin > 0 || rightMargin > 0) {
            collector.submitCustomGeometry(transform, FixedWidthFontRenderer.TERMINAL_TEXT, (pose, buffer) -> {
                var matrix = pose.pose();
                if (topMargin > 0) {
                    FixedWidthFontRenderer.drawQuad(matrix, buffer, x - leftMargin, y - topMargin, 0, width + leftMargin + rightMargin, topMargin, marginColour, light);
                }
                if (bottomMargin > 0) {
                    FixedWidthFontRenderer.drawQuad(matrix, buffer, x - leftMargin, y + height, 0, width + leftMargin + rightMargin, bottomMargin, marginColour, light);
                }
                if (leftMargin > 0) FixedWidthFontRenderer.drawQuad(matrix, buffer, x - leftMargin, y, 0, leftMargin, height, marginColour, light);
                if (rightMargin > 0) FixedWidthFontRenderer.drawQuad(matrix, buffer, x + width, y, 0, rightMargin, height, marginColour, light);
            });
        }

        collector.submitCustomGeometry(transform, prepared.entry().renderType, (pose, buffer) ->
            FixedWidthFontRenderer.drawTexture(pose.pose(), buffer, x, y, width, height, light));
        return true;
    }

    private static Entry upload(Terminal terminal, byte[] pixels, int width, int height) {
        var entry = textures.get(terminal);
        if (entry == null) {
            var id = freeIds.isEmpty() ? nextId++ : freeIds.pop();
            textures.put(terminal, entry = new Entry(id));
        }
        entry.lastUsed = FrameInfo.getRenderFrame();

        var version = terminal.getPixelVersion();
        if (entry.texture != null && entry.version == version && entry.width == width && entry.height == height) {
            return entry;
        }

        var textureManager = Minecraft.getInstance().getTextureManager();
        var texture = entry.texture;
        if (texture == null || entry.width != width || entry.height != height) {
            if (texture != null) textureManager.release(entry.location);
            var location = entry.location;
            texture = entry.texture = new DynamicTexture(location::toString, width, height, false);
            textureManager.register(location, texture);
            entry.width = width;
            entry.height = height;
        }

        var palette = terminal.getPalette();
        var colours = new int[Palette.PALETTE_SIZE];
        for (var i = 0; i < colours.length; i++) colours[i] = palette.getRenderColours(i) | 0xFF000000;

        var image = texture.getPixels();
        if (image == null) return entry;
        for (var row = 0; row < height; row++) {
            var offset = row * width;
            for (var column = 0; column < width; column++) image.setPixel(column, row, colours[pixels[offset + column] & 0xF]);
        }
        texture.upload();
        entry.version = version;
        return entry;
    }

    private static void sweep() {
        var now = FrameInfo.getRenderFrame();
        var iterator = textures.values().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            if (now - entry.lastUsed < UNUSED_FRAMES) continue;
            iterator.remove();
            if (entry.texture != null) Minecraft.getInstance().getTextureManager().release(entry.location);
            freeIds.push(entry.id);
        }
    }
}

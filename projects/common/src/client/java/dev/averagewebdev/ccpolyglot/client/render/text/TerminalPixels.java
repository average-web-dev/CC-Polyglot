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
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.IdentityHashMap;

import static dev.averagewebdev.ccpolyglot.client.render.RenderTypes.FULL_BRIGHT_LIGHTMAP;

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

    private static final class Entry {
        final int id;
        final ResourceLocation location;
        final RenderType renderType;
        @Nullable DynamicTexture texture;
        int width = -1, height = -1;
        int version = -1;
        long lastUsed;

        Entry(int id) {
            this.id = id;
            location = ResourceLocation.fromNamespaceAndPath("cc_polyglot", "dynamic/terminal_pixels_" + id);
            renderType = RenderType.text(location);
        }
    }

    /**
     * Draw a terminal's pixels, if it shows pixels.
     *
     * @param transform  The transformation into terminal space (one unit per pixel).
     * @param buffers    The buffers to draw with.
     * @param background An emitter of {@code RenderTypes.TERMINAL} from {@code buffers} for the margins; it must not be
     *                   used after this call, which takes another buffer.
     * @param x          The left edge of the pixels.
     * @param y          The top edge of the pixels.
     * @param terminal   The terminal.
     * @return Whether the terminal showed pixels and was drawn; otherwise draw its text.
     */
    public static boolean draw(
        PoseStack transform, MultiBufferSource buffers, FixedWidthFontRenderer.QuadEmitter background,
        float x, float y, Terminal terminal,
        float topMargin, float bottomMargin, float leftMargin, float rightMargin
    ) {
        RenderSystem.assertOnRenderThread();
        Entry entry;
        int width, height;
        int marginColour;
        synchronized (terminal) {
            var pixels = terminal.getPixels();
            if (pixels == null) return false;
            width = terminal.pixelWidth();
            height = terminal.pixelHeight();
            entry = upload(terminal, pixels, width, height);
            marginColour = terminal.getPalette().getRenderColours(0);
        }

        // The margins in colour 0 (black unless changed), the usual background of a canvas.
        if (topMargin > 0) {
            FixedWidthFontRenderer.drawQuad(background, x - leftMargin, y - topMargin, 0, width + leftMargin + rightMargin, topMargin, marginColour, FULL_BRIGHT_LIGHTMAP);
        }
        if (bottomMargin > 0) {
            FixedWidthFontRenderer.drawQuad(background, x - leftMargin, y + height, 0, width + leftMargin + rightMargin, bottomMargin, marginColour, FULL_BRIGHT_LIGHTMAP);
        }
        if (leftMargin > 0) FixedWidthFontRenderer.drawQuad(background, x - leftMargin, y, 0, leftMargin, height, marginColour, FULL_BRIGHT_LIGHTMAP);
        if (rightMargin > 0) FixedWidthFontRenderer.drawQuad(background, x + width, y, 0, rightMargin, height, marginColour, FULL_BRIGHT_LIGHTMAP);

        var emitter = FixedWidthFontRenderer.toVertexConsumer(transform, buffers.getBuffer(entry.renderType));
        FixedWidthFontRenderer.drawTexture(emitter, x, y, width, height, FULL_BRIGHT_LIGHTMAP);

        if (++drawsSinceSweep >= SWEEP_INTERVAL) {
            drawsSinceSweep = 0;
            sweep();
        }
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
            texture = entry.texture = new DynamicTexture(width, height, false);
            textureManager.register(entry.location, texture);
            entry.width = width;
            entry.height = height;
        }

        var palette = terminal.getPalette();
        var colours = new int[Palette.PALETTE_SIZE];
        for (var i = 0; i < colours.length; i++) colours[i] = FastColor.ABGR32.fromArgb32(palette.getRenderColours(i));

        var image = texture.getPixels();
        if (image == null) return entry;
        for (var row = 0; row < height; row++) {
            var offset = row * width;
            for (var column = 0; column < width; column++) image.setPixelRGBA(column, row, colours[pixels[offset + column] & 0xF]);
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

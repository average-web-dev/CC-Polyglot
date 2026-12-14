// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.peripheral;

import dev.averagewebdev.ccpolyglot.api.scripting.Event;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Index;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import org.jspecify.annotations.Nullable;

/**
 * Declarations of the events queued by CC's blocks and peripherals, which type {@code events.on} in the generated
 * TypeScript {@code EventMap}. The components are the event's arguments, in order; they must match what the queueing
 * code passes to {@code queueEvent}. {@code side} is the peripheral's attachment name.
 *
 * @see dev.averagewebdev.ccpolyglot.core.apis.events.CoreEvents
 */
public final class PeripheralEvents {
    private PeripheralEvents() {
    }

    /**
     * A modem received a message on an open channel. {@code distance} is {@code null} for messages from another
     * dimension.
     *
     * @cc-r.param message unknown
     */
    @Event("modem_message")
    public record ModemMessage(String side, int channel, int replyChannel, ScriptValue message, @Nullable Double distance) {
    }

    /** A monitor changed size. */
    @Event("monitor_resize")
    public record MonitorResize(String side) {
    }

    /**
     * An advanced monitor was right-clicked.
     *
     * @param side   The monitor's id.
     * @param x      The column touched, starting at 0.
     * @param y      The row touched, starting at 0.
     * @param pixelX The pixel column touched on the monitor's framebuffer grid (6 pixels per cell), starting at 0.
     * @param pixelY The pixel row touched (9 pixels per cell), starting at 0.
     */
    @Event("monitor_touch")
    public record MonitorTouch(String side, @Index int x, @Index int y, @Index int pixelX, @Index int pixelY) {
    }

    /** A disk was inserted into a disk drive. */
    @Event("disk")
    public record DiskInsert(String side) {
    }

    /** A disk was removed from a disk drive. */
    @Event("disk_eject")
    public record DiskEject(String side) {
    }

    /** A speaker has room for more audio after {@code playAudio} filled its buffer. */
    @Event("speaker_audio_empty")
    public record SpeakerAudioEmpty(String side) {
    }

    /** The turtle's inventory changed. */
    @Event("turtle_inventory")
    public record TurtleInventory() {
    }

    /**
     * Something was put into the turtle's burner, by a player in the turtle's screen or by a script
     * ({@code turtle.fillBurner}).
     */
    @Event("turtle_burner")
    public record TurtleBurner() {
    }

    /**
     * A flame in the turtle's burner went out: everything it gives has come in. {@code fuel} is what burnt (an item's
     * or a fluid's id), {@code energy} the energy (FE) it gave, {@code source} where it came from: {@code "burner"}
     * (an item from the burner's slot) or the side of the equipped tank that burnt or fed it.
     *
     * @cc-r.param source "burner" | "left" | "right"
     */
    @Event("turtle_burnt")
    public record TurtleBurnt(String fuel, long energy, String source) {
    }

    /**
     * A tool equipped on the turtle broke while digging or attacking and was removed. {@code side} is
     * {@code "left"} or {@code "right"}, {@code item} the tool's item id (e.g. {@code "minecraft:diamond_pickaxe"}).
     *
     * @cc-r.param side "left" | "right"
     */
    @Event("turtle_tool_broken")
    public record TurtleToolBroken(String side, String item) {
    }

    /** A command computer was sent arguments with {@code /ccpolyglot queue}: one event argument per word. */
    @Event("computer_command")
    public record ComputerCommand(String... args) {
    }
}

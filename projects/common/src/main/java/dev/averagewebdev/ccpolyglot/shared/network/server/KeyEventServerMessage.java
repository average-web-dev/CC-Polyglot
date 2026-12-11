// SPDX-FileCopyrightText: 2019 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.network.server;

import dev.averagewebdev.ccpolyglot.shared.computer.menu.ComputerMenu;
import dev.averagewebdev.ccpolyglot.shared.network.NetworkMessages;
import dev.averagewebdev.ccpolyglot.shared.network.codec.MoreStreamCodecs;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.inventory.AbstractContainerMenu;

/**
 * Queue a key event on the currently opened computer.
 */
public final class KeyEventServerMessage extends ComputerServerMessage {
    public static final StreamCodec<RegistryFriendlyByteBuf, KeyEventServerMessage> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, KeyEventServerMessage::containerId,
        MoreStreamCodecs.ofEnum(Action.class), x -> x.action,
        ByteBufCodecs.INT, x -> x.key,
        KeyEventServerMessage::new
    );

    private final Action action;
    private final int key;

    public KeyEventServerMessage(AbstractContainerMenu menu, Action action, int key) {
        this(menu.containerId, action, key);
    }

    private KeyEventServerMessage(int id, Action action, int key) {
        super(id);
        this.action = action;
        this.key = key;
    }

    @Override
    protected void handle(ServerNetworkContext context, ComputerMenu container) {
        var input = container.getInput().getComputerInput();
        switch (action) {
            case UP -> input.keyUp(key);
            case DOWN -> input.keyDown(key, false);
            case REPEAT -> input.keyDown(key, true);
            case CHAR -> input.charTyped((byte) key, false);
            case TEXT -> input.charTyped((byte) key, true);
        }
    }

    @Override
    public CustomPacketPayload.Type<KeyEventServerMessage> type() {
        return NetworkMessages.KEY_EVENT;
    }

    public enum Action {
        DOWN, REPEAT, UP, CHAR,
        /** A character the keyboard layout composed: Ctrl and Alt held for it are no shortcut. */
        TEXT,
    }
}

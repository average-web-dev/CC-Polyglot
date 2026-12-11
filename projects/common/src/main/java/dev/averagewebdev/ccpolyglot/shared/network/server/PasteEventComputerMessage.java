// SPDX-FileCopyrightText: 2025 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.network.server;

import dev.averagewebdev.ccpolyglot.core.input.ComputerInput;
import dev.averagewebdev.ccpolyglot.core.util.StringUtil;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ServerComputer;
import dev.averagewebdev.ccpolyglot.shared.computer.menu.ComputerMenu;
import dev.averagewebdev.ccpolyglot.shared.network.NetworkMessages;
import dev.averagewebdev.ccpolyglot.shared.network.codec.MoreStreamCodecs;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.inventory.AbstractContainerMenu;

import java.nio.ByteBuffer;

/**
 * Paste a string on a {@link ServerComputer}.
 *
 * @see ComputerInput#paste(ByteBuffer)
 */
public class PasteEventComputerMessage extends ComputerServerMessage {
    public static final StreamCodec<RegistryFriendlyByteBuf, PasteEventComputerMessage> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, PasteEventComputerMessage::containerId,
        MoreStreamCodecs.byteBuffer(StringUtil.MAX_PASTE_LENGTH), c -> c.text,
        PasteEventComputerMessage::new
    );

    private final ByteBuffer text;

    public PasteEventComputerMessage(AbstractContainerMenu menu, ByteBuffer text) {
        this(menu.containerId, text);
    }

    private PasteEventComputerMessage(int id, ByteBuffer text) {
        super(id);
        this.text = text;
    }

    @Override
    protected void handle(ServerNetworkContext context, ComputerMenu container) {
        container.getInput().getComputerInput().paste(text);
    }

    @Override
    public CustomPacketPayload.Type<PasteEventComputerMessage> type() {
        return NetworkMessages.PASTE_EVENT;
    }
}

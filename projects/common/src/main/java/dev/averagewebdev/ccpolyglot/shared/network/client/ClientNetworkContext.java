// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.network.client;

import dev.averagewebdev.ccpolyglot.shared.command.text.TableBuilder;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerState;
import dev.averagewebdev.ccpolyglot.shared.computer.terminal.TerminalState;
import dev.averagewebdev.ccpolyglot.shared.computer.upload.UploadResult;
import dev.averagewebdev.ccpolyglot.shared.peripheral.speaker.EncodedAudio;
import dev.averagewebdev.ccpolyglot.shared.peripheral.speaker.SpeakerPosition;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.JukeboxSong;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/**
 * The context under which clientbound packets are evaluated.
 */
public interface ClientNetworkContext {
    void handleChatTable(TableBuilder table);

    void handleComputerTerminal(int containerId, TerminalState terminal);

    void handleMonitorData(BlockPos pos, @Nullable TerminalState terminal);

    void handlePlayRecord(BlockPos pos, @Nullable Holder<JukeboxSong> sound);

    void handlePocketComputerData(UUID instanceId, ComputerState state, int lightState, @Nullable TerminalState terminal);

    void handlePocketComputerDeleted(UUID instanceId);

    void handleSpeakerAudio(UUID source, SpeakerPosition.Message position, float volume, EncodedAudio audio);

    void handleSpeakerMove(UUID source, SpeakerPosition.Message position);

    void handleSpeakerPlay(UUID source, SpeakerPosition.Message position, ResourceLocation sound, float volume, float pitch);

    void handleSpeakerStop(UUID source);

    void handleUploadResult(int containerId, UploadResult result, @Nullable Component errorMessage);
}

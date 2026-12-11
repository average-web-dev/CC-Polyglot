// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis.handles;

import dev.averagewebdev.ccpolyglot.test.core.filesystem.ReadableChannelContract;

import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;

public class ByteBufferChannelTest implements ReadableChannelContract {
    @Override
    public SeekableByteChannel wrap(byte[] contents) {
        return new ByteBufferChannel(ByteBuffer.wrap(contents));
    }
}

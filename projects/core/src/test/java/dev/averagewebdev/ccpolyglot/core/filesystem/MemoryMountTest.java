// SPDX-FileCopyrightText: 2023 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.filesystem;

import dev.averagewebdev.ccpolyglot.api.filesystem.Mount;
import dev.averagewebdev.ccpolyglot.api.filesystem.WritableMount;
import dev.averagewebdev.ccpolyglot.test.core.filesystem.MountContract;
import dev.averagewebdev.ccpolyglot.test.core.filesystem.WritableMountContract;
import org.opentest4j.TestAbortedException;

import static dev.averagewebdev.ccpolyglot.api.filesystem.MountConstants.EPOCH;

public class MemoryMountTest implements MountContract, WritableMountContract {
    @Override
    public Mount createSkeleton() {
        var mount = new MemoryMount();
        mount.addFile("f.lua", "");
        mount.addFile("dir/file.lua", "print('testing')", EPOCH, MODIFY_TIME);
        return mount;
    }

    @Override
    public MountAccess createMount(long capacity) {
        var mount = new MemoryMount(capacity);
        return new MountAccess() {
            @Override
            public WritableMount mount() {
                return mount;
            }

            @Override
            public void makeReadOnly(String path) {
                throw new TestAbortedException("Not supported for MemoryMount");
            }

            @Override
            public void ensuresExist() {
            }

            @Override
            public long computeRemainingSpace() {
                return mount.getRemainingSpace();
            }
        };
    }
}

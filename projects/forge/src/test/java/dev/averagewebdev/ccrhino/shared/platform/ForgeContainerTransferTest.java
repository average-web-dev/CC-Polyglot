// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.shared.platform;

import dev.averagewebdev.ccrhino.test.shared.WithMinecraft;
import dev.averagewebdev.ccrhino.test.shared.platform.ContainerTransferContract;
import net.minecraft.world.Container;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

@WithMinecraft
public class ForgeContainerTransferTest implements ContainerTransferContract {
    @Override
    public ContainerTransfer.Slotted wrap(Container container) {
        return new ForgeContainerTransfer(new InvWrapper(container));
    }
}

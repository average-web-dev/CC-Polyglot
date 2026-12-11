// SPDX-FileCopyrightText: 2018 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.network.wired;

import dev.averagewebdev.ccpolyglot.api.network.PacketSender;


/**
 * An object on a wired network capable of sending packets.
 * <p>
 * Unlike a regular {@link PacketSender}, this must be associated with the node you are attempting to
 * to send the packet from.
 *
 * @see WiredElement
 */
public interface WiredSender extends PacketSender {
    /**
     * The node in the network representing this object.
     * <p>
     * This should be used as a proxy for the main network. One should send packets
     * and register receivers through this object.
     *
     * @return The node for this element.
     */
    WiredNode getNode();
}

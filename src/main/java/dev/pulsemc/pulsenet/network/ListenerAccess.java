package dev.pulsemc.pulsenet.network;

import net.minecraft.network.Connection;

/**
 * Added to {@code ServerCommonPacketListenerImpl} by mixin.
 */
public interface ListenerAccess {

   Connection pulsenet$getConnection();
}

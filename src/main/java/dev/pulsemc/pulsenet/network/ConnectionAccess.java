package dev.pulsemc.pulsenet.network;

import dev.pulsemc.pulsenet.network.probe.ConnectionProbe;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.protocol.Packet;
import org.jspecify.annotations.Nullable;

/**
 * Duck interface applied to Connection via mixin
 * to expose internal channel and flush/send methods.
 */
public interface ConnectionAccess {
   Channel pulsenet$getChannel();
   
   void pulsenet$flushChannel();
   
   void pulsenet$sendNoFlush(Packet<?> packet, @Nullable ChannelFutureListener listener);

   /** Null when the connection is not probed (client side, or metrics were off when it connected). */
   @Nullable ConnectionProbe pulsenet$getProbe();
}



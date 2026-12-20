package net.borisshoes.pulsenet.accessors;

import io.netty.channel.Channel;
import net.borisshoes.pulsenet.network.probe.ConnectionProbe;
import org.jspecify.annotations.Nullable;

public interface ConnectionAccessor {
   
   @Nullable ConnectionProbe pulsenet$getProbe();
   
   @Nullable Channel pulsenet$getChannel();
   
   int pulsenet$getClientProtocol();
   
   void pulsenet$setClientProtocol(int version);
   
   boolean pulsenet$isBenchAllowed();
   
   void pulsenet$setBenchAllowed(boolean allowed);
   
   long pulsenet$getPendingWriteBytes();
}

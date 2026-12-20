package net.borisshoes.pulsenet.callbacks;

import net.borisshoes.pulsenet.accessors.ConnectionAccessor;
import net.borisshoes.pulsenet.accessors.ListenerAccessor;
import net.borisshoes.pulsenet.bench.BenchRunner;
import net.borisshoes.pulsenet.feature.Features;
import net.borisshoes.pulsenet.network.ParticleGate;
import net.borisshoes.pulsenet.network.probe.ConnectionProbe;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public class TickCallback {
   
   public static void onStartTick(MinecraftServer server){
      sampleBacklog(server);
      BenchRunner.earlyTick(server);
   }
   
   public static void onTick(MinecraftServer server){
      BenchRunner.lateTick(server);
   }
   
   // Anything still waiting in Netty's buffer when a tick starts is data the last tick could not get out
   private static void sampleBacklog(MinecraftServer server){
      // Off, no connection is over the line, which also clears any that were
      long threshold = Features.SHED_PARTICLES_WHEN_BACKED_UP.isActive() ? ParticleGate.shedThresholdBytes() : Long.MAX_VALUE;
      for(ServerPlayer player : server.getPlayerList().getPlayers()){
         ListenerAccessor listener = (ListenerAccessor) player.connection;
         ConnectionAccessor connection = (ConnectionAccessor) listener.pulsenet$getConnection();
         long pending = connection.pulsenet$getPendingWriteBytes();
         listener.pulsenet$sampleBacklog(pending, threshold);
         ConnectionProbe probe = connection.pulsenet$getProbe();
         if(probe != null){
            probe.recordBacklog(pending);
         }
      }
   }
}

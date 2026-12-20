package net.borisshoes.pulsenet.network.probe;

import io.netty.channel.Channel;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class PacketProbe {
   
   private static final Set<ConnectionProbe> active = ConcurrentHashMap.newKeySet();
   private static ProbeSnapshot retired = new ProbeSnapshot();
   private static int retiredConnections = 0;
   private static volatile long startNanos = System.nanoTime();
   
   // Must run on the channel's event loop
   public static ConnectionProbe install(Channel channel){
      ConnectionProbe probe = new ConnectionProbe();
      channel.attr(ConnectionProbe.KEY).set(probe);
      channel.pipeline().addFirst(WireProbeHandler.NAME, new WireProbeHandler(probe));
      active.add(probe);
      return probe;
   }
   
   static synchronized void retire(ConnectionProbe probe){
      if(!active.remove(probe)) return;
      probe.addTo(retired);
      retiredConnections++;
   }
   
   public static synchronized ProbeSnapshot snapshot(){
      ProbeSnapshot snapshot = new ProbeSnapshot();
      snapshot.merge(retired);
      for(ConnectionProbe probe : active){
         probe.addTo(snapshot);
      }
      snapshot.connections = active.size() + retiredConnections;
      snapshot.elapsedSeconds = (System.nanoTime() - startNanos) / 1.0e9;
      return snapshot;
   }
   
   public static ProbeSnapshot snapshot(ConnectionProbe probe){
      ProbeSnapshot snapshot = new ProbeSnapshot();
      probe.addTo(snapshot);
      snapshot.connections = 1;
      snapshot.elapsedSeconds = (System.nanoTime() - probe.startNanos()) / 1.0e9;
      return snapshot;
   }
   
   public static synchronized void reset(){
      retired = new ProbeSnapshot();
      retiredConnections = 0;
      active.forEach(ConnectionProbe::reset);
      HoldStats.reset();
      TickStats.reset();
      ParticleStats.reset();
      ContainerStats.reset();
      PacketSources.reset();
      MobVelocityStats.reset();
      startNanos = System.nanoTime();
   }
}

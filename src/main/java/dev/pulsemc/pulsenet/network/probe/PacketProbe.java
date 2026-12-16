package dev.pulsemc.pulsenet.network.probe;

import io.netty.channel.Channel;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks every probed connection and combines them into server-wide reports.
 * Totals from disconnected players are kept until the next {@link #reset()}.
 */
public final class PacketProbe {

   private static final Set<ConnectionProbe> active = ConcurrentHashMap.newKeySet();
   private static ProbeSnapshot retired = new ProbeSnapshot();
   private static int retiredConnections = 0;
   private static volatile long startNanos = System.nanoTime();

   private PacketProbe(){
   }

   /** Attaches a probe to a channel. Must run on the channel's event loop. */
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

   /** Combined totals for the whole server since the last reset. */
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

   /** Totals for one connection since it connected or the last reset, whichever is later. */
   public static ProbeSnapshot snapshot(ConnectionProbe probe){
      ProbeSnapshot snapshot = new ProbeSnapshot();
      probe.addTo(snapshot);
      snapshot.connections = 1;
      snapshot.elapsedSeconds = (System.nanoTime() - probe.startNanos()) / 1.0e9;
      return snapshot;
   }

   /** Starts a new measurement window. */
   public static synchronized void reset(){
      retired = new ProbeSnapshot();
      retiredConnections = 0;
      active.forEach(ConnectionProbe::reset);
      startNanos = System.nanoTime();
   }
}

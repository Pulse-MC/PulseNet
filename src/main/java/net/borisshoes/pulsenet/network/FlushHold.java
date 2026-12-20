package net.borisshoes.pulsenet.network;

import net.borisshoes.pulsenet.accessors.ListenerAccessor;
import net.borisshoes.pulsenet.feature.Feature;
import net.borisshoes.pulsenet.network.probe.HoldStats;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// Server thread only, never nested. Holds with vanilla's own switch, so nothing is reordered or dropped
public class FlushHold {
   
   public static final long MAX_WAIT_NANOS = 1_000_000;
   
   private static volatile @Nullable FlushHold open;
   
   private final List<ListenerAccessor> held = new ArrayList<>();
   private @Nullable Feature current;
   private @Nullable Thread owner;
   private long startNanos;
   private long lastFlushNanos;
   private int earlyFlushes;
   
   // A listener whose flushing is already suspended belongs to whoever suspended it and is left alone
   public void begin(Feature feature, Iterable<? extends ServerCommonPacketListenerImpl> listeners){
      if(current != null){
         end();
      }
      if(!feature.isActive()) return;
      current = feature;
      owner = Thread.currentThread();
      startNanos = System.nanoTime();
      lastFlushNanos = startNanos;
      earlyFlushes = 0;
      open = this;
      for(ServerCommonPacketListenerImpl listener : listeners){
         ListenerAccessor access = (ListenerAccessor) listener;
         if(access.pulsenet$beginHold()){
            held.add(access);
         }
      }
   }
   
   public int end(){
      if(open == this){
         open = null;
      }
      int flushed = earlyFlushes;
      earlyFlushes = 0;
      for(ListenerAccessor access : held){
         if(access.pulsenet$endHold()){
            flushed++;
         }
      }
      held.clear();
      if(current != null){
         HoldStats.record(current.id(), System.nanoTime() - startNanos, flushed);
         current = null;
      }
      return flushed;
   }
   
   // A client's packet processor calls this too, but a hold only answers to the thread that opened it
   public static void afterPacketHandled(){
      FlushHold hold = open;
      if(hold != null && hold.owner == Thread.currentThread()){
         hold.flushIfWaitingLongerThan(MAX_WAIT_NANOS);
      }
   }
   
   public void flushIfWaitingLongerThan(long nanos){
      if(current == null) return;
      long now = System.nanoTime();
      if(now - lastFlushNanos < nanos) return;
      lastFlushNanos = now;
      for(ListenerAccessor access : held){
         if(access.pulsenet$flushHeld()){
            earlyFlushes++;
         }
      }
   }
}

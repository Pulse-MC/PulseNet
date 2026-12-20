package net.borisshoes.pulsenet.network.probe;

import java.util.concurrent.atomic.AtomicLong;

public class TickStats {
   
   public record Totals(long ticks, long totalNanos, long maxNanos, long packetPhaseNanos, long packetPhaseMaxNanos) {
      public double averageMillis(){
         return ticks == 0 ? 0 : totalNanos / 1.0e6 / ticks;
      }
      
      public double maxMillis(){
         return maxNanos / 1.0e6;
      }
      
      public double packetPhaseAverageMillis(){
         return ticks == 0 ? 0 : packetPhaseNanos / 1.0e6 / ticks;
      }
      
      public double packetPhaseMaxMillis(){
         return packetPhaseMaxNanos / 1.0e6;
      }
   }
   
   // Written by the server thread, read by whoever asks for a report
   private static final AtomicLong TICKS = new AtomicLong();
   private static final AtomicLong TOTAL = new AtomicLong();
   private static final AtomicLong MAX = new AtomicLong();
   private static final AtomicLong PACKET_PHASE = new AtomicLong();
   private static final AtomicLong PACKET_PHASE_MAX = new AtomicLong();
   
   public static void record(long packetPhaseNanos, long totalNanos){
      TICKS.incrementAndGet();
      TOTAL.addAndGet(totalNanos);
      MAX.accumulateAndGet(totalNanos, Math::max);
      PACKET_PHASE.addAndGet(packetPhaseNanos);
      PACKET_PHASE_MAX.accumulateAndGet(packetPhaseNanos, Math::max);
   }
   
   public static Totals snapshot(){
      return new Totals(TICKS.get(), TOTAL.get(), MAX.get(), PACKET_PHASE.get(), PACKET_PHASE_MAX.get());
   }
   
   public static void reset(){
      for(AtomicLong counter : new AtomicLong[]{TICKS, TOTAL, MAX, PACKET_PHASE, PACKET_PHASE_MAX}){
         counter.set(0);
      }
   }
}

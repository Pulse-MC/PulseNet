package net.borisshoes.pulsenet.network.probe;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

public class HoldStats {
   
   public record Totals(long holds, long flushes, long totalNanos, long maxNanos) {
      public double averageMillis(){
         return holds == 0 ? 0 : totalNanos / 1.0e6 / holds;
      }
      
      public double maxMillis(){
         return maxNanos / 1.0e6;
      }
   }
   
   // Written by the server thread, read by whoever asks for a report
   private static final Map<String, long[]> STATS = new ConcurrentHashMap<>();
   
   public static void record(String id, long nanos, int flushes){
      STATS.compute(id, (key, totals) -> {
         long[] updated = totals == null ? new long[4] : totals.clone();
         updated[0]++;
         updated[1] += flushes;
         updated[2] += nanos;
         updated[3] = Math.max(updated[3], nanos);
         return updated;
      });
   }
   
   public static Map<String, Totals> snapshot(){
      Map<String, Totals> snapshot = new TreeMap<>();
      STATS.forEach((id, totals) -> snapshot.put(id, new Totals(totals[0], totals[1], totals[2], totals[3])));
      return snapshot;
   }
   
   public static void reset(){
      STATS.clear();
   }
}

package net.borisshoes.pulsenet.network.probe;

import java.util.concurrent.atomic.AtomicLong;

public class ParticleStats {
   
   public record Totals(long droppedForSetting, long rewrittenForSetting, long particlesSpared, long shedForBacklog,
                        long runsSent, long packetsInRuns) {
   }
   
   private static final AtomicLong DROPPED = new AtomicLong();
   private static final AtomicLong REWRITTEN = new AtomicLong();
   private static final AtomicLong SPARED = new AtomicLong();
   private static final AtomicLong SHED = new AtomicLong();
   private static final AtomicLong RUNS = new AtomicLong();
   private static final AtomicLong IN_RUNS = new AtomicLong();
   
   public static void droppedForSetting(int particles){
      DROPPED.incrementAndGet();
      SPARED.addAndGet(particles);
   }
   
   public static void rewrittenForSetting(int particlesLeftOut){
      REWRITTEN.incrementAndGet();
      SPARED.addAndGet(particlesLeftOut);
   }
   
   public static void shedForBacklog(){
      SHED.incrementAndGet();
   }
   
   public static void runSent(int packets){
      RUNS.incrementAndGet();
      IN_RUNS.addAndGet(packets);
   }
   
   public static Totals snapshot(){
      return new Totals(DROPPED.get(), REWRITTEN.get(), SPARED.get(), SHED.get(), RUNS.get(), IN_RUNS.get());
   }
   
   public static void reset(){
      for(AtomicLong counter : new AtomicLong[]{DROPPED, REWRITTEN, SPARED, SHED, RUNS, IN_RUNS}){
         counter.set(0);
      }
   }
}

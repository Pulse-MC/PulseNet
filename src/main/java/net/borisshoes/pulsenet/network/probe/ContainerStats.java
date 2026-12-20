package net.borisshoes.pulsenet.network.probe;

import java.util.concurrent.atomic.AtomicLong;

public class ContainerStats {
   
   public record Totals(long containers, long packets, long bytes) {
   }
   
   private static final AtomicLong CONTAINERS = new AtomicLong();
   private static final AtomicLong PACKETS = new AtomicLong();
   private static final AtomicLong BYTES = new AtomicLong();
   
   public static void sent(int packets, int bytes){
      CONTAINERS.incrementAndGet();
      PACKETS.addAndGet(packets);
      BYTES.addAndGet(bytes);
   }
   
   public static Totals snapshot(){
      return new Totals(CONTAINERS.get(), PACKETS.get(), BYTES.get());
   }
   
   public static void reset(){
      CONTAINERS.set(0);
      PACKETS.set(0);
      BYTES.set(0);
   }
}

package net.borisshoes.pulsenet.network.probe;

import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicLongArray;

public class MobVelocityStats {
   
   public static final int[] BAND_THOUSANDTHS = {5, 10, 20, 50, 100, 200};
   
   public record Totals(long wanted, long forced, long heldBack, long[] bands, long pushesPaced) {
   }
   
   private static final AtomicLong WANTED = new AtomicLong();
   private static final AtomicLong FORCED = new AtomicLong();
   private static final AtomicLong HELD_BACK = new AtomicLong();
   private static final AtomicLong PUSHES_PACED = new AtomicLong();
   private static final AtomicLongArray BANDS = new AtomicLongArray(BAND_THOUSANDTHS.length + 1);
   
   public static void record(double differenceSq, boolean forced){
      WANTED.incrementAndGet();
      if(forced) FORCED.incrementAndGet();
      double thousandths = Math.sqrt(differenceSq) * 1000.0;
      int band = 0;
      while(band < BAND_THOUSANDTHS.length && thousandths >= BAND_THOUSANDTHS[band]){
         band++;
      }
      BANDS.incrementAndGet(band);
   }
   
   public static void heldBack(){
      HELD_BACK.incrementAndGet();
   }
   
   public static void pushPaced(){
      PUSHES_PACED.incrementAndGet();
   }
   
   public static Totals snapshot(){
      long[] bands = new long[BANDS.length()];
      for(int i = 0; i < bands.length; i++){
         bands[i] = BANDS.get(i);
      }
      return new Totals(WANTED.get(), FORCED.get(), HELD_BACK.get(), bands, PUSHES_PACED.get());
   }
   
   public static String bandName(int band){
      String from = band == 0 ? "0" : thousandths(BAND_THOUSANDTHS[band - 1]);
      return band == BAND_THOUSANDTHS.length ? from + "+" : from + "-" + thousandths(BAND_THOUSANDTHS[band]);
   }
   
   private static String thousandths(int value){
      return String.valueOf(value / 1000.0);
   }
   
   public static void reset(){
      WANTED.set(0);
      FORCED.set(0);
      HELD_BACK.set(0);
      PUSHES_PACED.set(0);
      for(int i = 0; i < BANDS.length(); i++){
         BANDS.set(i, 0);
      }
   }
}

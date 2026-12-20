package net.borisshoes.pulsenet.bench;

import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

public interface Scenario {
   
   String id();
   
   int defaultAmount();
   
   @Nullable Component setUp(BenchContext context);
   
   default boolean isReady(BenchContext context){
      return true;
   }
   
   default void start(BenchContext context){
   }
   
   default void tick(BenchContext context, int tick){
   }
   
   default void earlyTick(BenchContext context, int tick){
   }
   
   default void lateTick(BenchContext context, int tick){
   }
   
   default boolean isFinished(BenchContext context, int tick){
      return tick >= context.amount();
   }
   
   default void tearDown(BenchContext context){
   }
}

package net.borisshoes.pulsenet.bench.scenario;

import net.borisshoes.pulsenet.bench.BenchContext;
import net.borisshoes.pulsenet.bench.Scenario;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

public class IdleScenario implements Scenario {
   
   @Override
   public String id(){
      return "idle";
   }
   
   @Override
   public int defaultAmount(){
      return 200;
   }
   
   @Override
   public @Nullable Component setUp(BenchContext context){
      context.buildPlatform(BenchContext.SITE_A, 4);
      context.placePlayer(BenchContext.SITE_A);
      return null;
   }
}

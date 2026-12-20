package net.borisshoes.pulsenet.bench.scenario;

import net.borisshoes.pulsenet.bench.BenchContext;
import net.borisshoes.pulsenet.bench.Scenario;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

public class HolderScenario implements Scenario {
   
   private static final int SIDE = 10;
   
   private HolderGrid grid;
   
   @Override
   public String id(){
      return "holders";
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
   
   @Override
   public void start(BenchContext context){
      // Built once measuring has begun, so their spawn packets are counted
      grid = new HolderGrid(context, BenchContext.SITE_A, SIDE);
      context.note("holders", grid.holders());
      context.note("animated_elements", grid.animatedElements());
   }
   
   @Override
   public void tick(BenchContext context, int tick){
      if(grid != null) grid.animate(tick);
   }
   
   @Override
   public void tearDown(BenchContext context){
      grid = null;
   }
}

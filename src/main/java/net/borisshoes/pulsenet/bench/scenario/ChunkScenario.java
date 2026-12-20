package net.borisshoes.pulsenet.bench.scenario;

import net.borisshoes.pulsenet.bench.BenchContext;
import net.borisshoes.pulsenet.bench.Scenario;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

public class ChunkScenario implements Scenario {
   
   private static final int HOLDER_SIDE = 16;
   private static final int TIMEOUT_TICKS = 1200;
   
   private final String id;
   private final boolean withHolders;
   
   private int warmUpStep;
   private int teleports;
   private int ticksAtSite;
   private boolean atSiteB;
   
   public ChunkScenario(String id, boolean withHolders){
      this.id = id;
      this.withHolders = withHolders;
   }
   
   @Override
   public String id(){
      return id;
   }
   
   @Override
   public int defaultAmount(){
      return 6;
   }
   
   @Override
   public @Nullable Component setUp(BenchContext context){
      context.buildPlatform(BenchContext.SITE_A, 4);
      context.buildPlatform(BenchContext.SITE_B, 4);
      // Kept loaded for the whole run, so a teleport waits for the sending and not for the disk
      int blocks = (context.server().getPlayerList().getViewDistance() + 1) * 16;
      context.forceChunksAround(BenchContext.SITE_A, blocks);
      context.forceChunksAround(BenchContext.SITE_B, blocks);
      context.note("view_distance", context.server().getPlayerList().getViewDistance());
      if(withHolders){
         HolderGrid grid = new HolderGrid(context, BenchContext.SITE_B, HOLDER_SIDE);
         context.note("holders", grid.holders());
      }
      warmUpStep = 0;
      teleports = 0;
      ticksAtSite = 0;
      context.placePlayer(BenchContext.SITE_B);
      return null;
   }
   
   @Override
   public boolean isReady(BenchContext context){
      if(warmUpStep == 0){
         if(!context.chunksHaveArrived()) return false;
         context.placePlayer(BenchContext.SITE_A);
         atSiteB = false;
         warmUpStep = 1;
      }
      return true;
   }
   
   @Override
   public void start(BenchContext context){
      hop(context);
   }
   
   @Override
   public void tick(BenchContext context, int tick){
      ticksAtSite++;
      if(context.chunksHaveArrived() || ticksAtSite > TIMEOUT_TICKS){
         context.note("teleport_" + teleports + "_ticks", Math.max(0, ticksAtSite - BenchContext.quietTicks()));
         context.note("teleport_" + teleports + "_to", atSiteB ? "b" : "a");
         teleports++;
         if(teleports < context.amount()){
            hop(context);
         }
      }
   }
   
   @Override
   public boolean isFinished(BenchContext context, int tick){
      return teleports >= context.amount();
   }
   
   private void hop(BenchContext context){
      atSiteB = !atSiteB;
      BlockPos site = atSiteB ? BenchContext.SITE_B : BenchContext.SITE_A;
      context.placePlayer(site);
      ticksAtSite = 0;
   }
}

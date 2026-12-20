package net.borisshoes.pulsenet.bench.scenario;

import net.borisshoes.pulsenet.bench.BenchContext;
import net.borisshoes.pulsenet.bench.Scenario;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// The cows have no AI and are moved by the scenario, so every run sends the same packets
public class EntityScenario implements Scenario {
   
   private static final int RADIUS = 8;
   private static final int COWS = 80;
   private static final int RINGS = 4;
   private static final double TURN = 0.05;
   
   private final List<Cow> herd = new ArrayList<>();
   
   @Override
   public String id(){
      return "entities";
   }
   
   @Override
   public int defaultAmount(){
      return 200;
   }
   
   @Override
   public @Nullable Component setUp(BenchContext context){
      BlockPos site = BenchContext.SITE_A;
      context.buildPlatform(site, RADIUS);
      context.placePlayer(site);
      
      herd.clear();
      for(int i = 0; i < COWS; i++){
         Cow cow = EntityTypes.COW.create(context.level(), EntitySpawnReason.COMMAND);
         if(cow == null) continue;
         cow.setNoAi(true);
         cow.setNoGravity(true);
         cow.setSilent(true);
         cow.setPersistenceRequired();
         herd.add(cow);
         place(cow, herd.size() - 1, 0);
         context.spawn(cow);
      }
      context.note("entities", herd.size());
      return null;
   }
   
   @Override
   public void tick(BenchContext context, int tick){
      for(int i = 0; i < herd.size(); i++){
         place(herd.get(i), i, tick + 1);
      }
   }
   
   @Override
   public void tearDown(BenchContext context){
      herd.clear();
   }
   
   private static void place(Cow cow, int index, int tick){
      Vec3 now = position(index, tick);
      Vec3 before = position(index, tick - 1);
      Vec3 step = now.subtract(before);
      float yaw = (float) Math.toDegrees(Math.atan2(-step.x, step.z));
      if(tick == 0){
         cow.snapTo(now, yaw, 0);
      }else{
         cow.setPos(now.x, now.y, now.z);
         cow.setYRot(yaw);
      }
      cow.setYHeadRot(yaw);
      cow.setYBodyRot(yaw);
      cow.setDeltaMovement(step);
   }
   
   private static Vec3 position(int index, int tick){
      int ring = index % RINGS;
      double radius = 2.5 + ring * (RADIUS - 3.5) / (RINGS - 1);
      double angle = Math.PI * 2 * (index / RINGS) / Math.ceil(COWS / (double) RINGS) + tick * TURN * 2.5 / radius;
      BlockPos site = BenchContext.SITE_A;
      return new Vec3(site.getX() + 0.5 + radius * Math.cos(angle), site.getY(), site.getZ() + 0.5 + radius * Math.sin(angle));
   }
}

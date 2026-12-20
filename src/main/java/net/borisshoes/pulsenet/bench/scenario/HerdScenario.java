package net.borisshoes.pulsenet.bench.scenario;

import net.borisshoes.pulsenet.bench.BenchContext;
import net.borisshoes.pulsenet.bench.Scenario;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import org.jspecify.annotations.Nullable;

public class HerdScenario implements Scenario {
   
   private static final int POOL_MIN_X = -3;
   private static final int POOL_MAX_X = 3;
   private static final int POOL_MIN_Z = 3;
   private static final int POOL_MAX_Z = 6;
   
   private record Group(EntityType<? extends Mob> type, int count, boolean inPool) {
   }
   
   private static final Group[] ROOMY = {
         new Group(EntityTypes.COW, 30, false), new Group(EntityTypes.SHEEP, 20, false), new Group(EntityTypes.PIG, 20, false),
         new Group(EntityTypes.CHICKEN, 10, false), new Group(EntityTypes.IRON_GOLEM, 4, false), new Group(EntityTypes.SQUID, 6, true)};
   private static final Group[] PACKED = {
         new Group(EntityTypes.COW, 30, false), new Group(EntityTypes.SHEEP, 20, false), new Group(EntityTypes.PIG, 20, false),
         new Group(EntityTypes.CHICKEN, 10, false)};
   
   private final String id;
   private final boolean packed;
   private final int radius;
   
   public HerdScenario(String id, boolean packed){
      this.id = id;
      this.packed = packed;
      this.radius = packed ? 3 : 9;
   }
   
   @Override
   public String id(){
      return id;
   }
   
   @Override
   public int defaultAmount(){
      return 400;
   }
   
   @Override
   public @Nullable Component setUp(BenchContext context){
      BlockPos site = BenchContext.SITE_A;
      context.buildPlatform(site, 9);
      for(int x = -radius; x <= radius; x++){
         for(int z = -radius; z <= radius; z++){
            if(Math.abs(x) == radius || Math.abs(z) == radius){
               context.setBlock(site.offset(x, 0, z), Blocks.BARRIER.defaultBlockState());
               context.setBlock(site.offset(x, 1, z), Blocks.BARRIER.defaultBlockState());
            }
         }
      }
      if(!packed){
         for(int x = POOL_MIN_X - 1; x <= POOL_MAX_X + 1; x++){
            for(int z = POOL_MIN_Z - 1; z <= POOL_MAX_Z + 1; z++){
               boolean water = x >= POOL_MIN_X && x <= POOL_MAX_X && z >= POOL_MIN_Z && z <= POOL_MAX_Z;
               context.setBlock(site.offset(x, -3, z), Blocks.BARRIER.defaultBlockState());
               context.setBlock(site.offset(x, -2, z), water ? Blocks.WATER.defaultBlockState() : Blocks.BARRIER.defaultBlockState());
               if(water){
                  context.setBlock(site.offset(x, -1, z), Blocks.WATER.defaultBlockState());
               }
            }
         }
      }
      context.placePlayer(packed ? site.offset(0, 0, radius + 3) : site);
      
      int inside = radius - 1;
      int perRow = packed ? 10 : 14;
      int spawned = 0;
      for(Group group : packed ? PACKED : ROOMY){
         for(int i = 0; i < group.count(); i++){
            Mob mob = group.type().create(context.level(), EntitySpawnReason.COMMAND);
            if(mob == null) continue;
            mob.setSilent(true);
            mob.setPersistenceRequired();
            double x;
            double y;
            double z;
            if(group.inPool()){
               x = site.getX() + 0.5 + POOL_MIN_X + i % (POOL_MAX_X - POOL_MIN_X + 1);
               y = site.getY() - 2;
               z = site.getZ() + 0.5 + POOL_MIN_Z + i % (POOL_MAX_Z - POOL_MIN_Z + 1);
            }else{
               x = site.getX() + 0.5 - inside + spawned % perRow * (inside * 2.0 / (perRow - 1));
               y = site.getY();
               z = site.getZ() + 0.5 - inside + spawned / perRow * (packed ? inside * 2.0 / 7 : 1.4);
               spawned++;
            }
            mob.snapTo(x, y, z, context.level().getRandom().nextFloat() * 360, 0);
            context.spawn(mob);
         }
         context.note("herd_" + BuiltInRegistries.ENTITY_TYPE.getKey(group.type()).getPath(), group.count());
      }
      return null;
   }
   
   @Override
   public void tick(BenchContext context, int tick){
   }
}

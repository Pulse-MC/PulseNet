package net.borisshoes.pulsenet.network;

import net.borisshoes.pulsenet.feature.Features;
import net.borisshoes.pulsenet.network.probe.MobVelocityStats;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.entity.animal.dolphin.Dolphin;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.animal.nautilus.AbstractNautilus;
import net.minecraft.world.entity.animal.squid.Squid;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.breeze.Breeze;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class MobVelocity {
   
   // Their client-side code reads velocity for something a player can see: docs/results/26.4/mob-velocity.md
   private static final List<Class<? extends Mob>> KEEP = List.of(
         Bee.class, Dolphin.class, Squid.class, Wolf.class, IronGolem.class, Breeze.class, Guardian.class,
         AbstractNautilus.class, EnderDragon.class, WitherBoss.class);
   
   public static final int DEFAULT_THRESHOLD_THOUSANDTHS = 50;
   
   public static final int DEFAULT_INTERVAL_TICKS = 10;
   
   private static volatile double threshold = DEFAULT_THRESHOLD_THOUSANDTHS / 1000.0;
   private static volatile double thresholdSq = square(DEFAULT_THRESHOLD_THOUSANDTHS / 1000.0);
   private static volatile int interval = DEFAULT_INTERVAL_TICKS;
   private static volatile Set<Identifier> alsoThinned = Set.of();
   private static final Map<EntityType<?>, Boolean> thinnedTypes = new ConcurrentHashMap<>();
   
   private static double square(double value){
      return value * value;
   }
   
   public static double threshold(){
      return threshold;
   }
   
   public static void setThresholdThousandths(int thousandths){
      threshold = thousandths / 1000.0;
      thresholdSq = square(thousandths / 1000.0);
   }
   
   public static int interval(){
      return interval;
   }
   
   public static void setInterval(int ticks){
      interval = Math.max(1, ticks);
   }
   
   public static void setAlsoThinned(List<String> ids){
      Set<Identifier> parsed = new HashSet<>();
      for(String id : ids){
         Identifier identifier = Identifier.tryParse(id.trim());
         if(identifier != null) parsed.add(identifier);
      }
      alsoThinned = Set.copyOf(parsed);
      thinnedTypes.clear();
   }
   
   public static boolean isThinnedType(Entity entity){
      if(!(entity instanceof Mob)) return false;
      Boolean thinned = thinnedTypes.get(entity.getType());
      if(thinned == null){
         thinned = decide(entity);
         thinnedTypes.put(entity.getType(), thinned);
      }
      return thinned;
   }
   
   private static boolean decide(Entity entity){
      return thins(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()), entity.getClass());
   }
   
   static boolean thins(Identifier id, Class<?> entityClass){
      if(!Mob.class.isAssignableFrom(entityClass)) return false;
      if(alsoThinned.contains(id)) return true;
      if(!id.getNamespace().equals(Identifier.DEFAULT_NAMESPACE)) return false;
      for(Class<? extends Mob> kept : KEEP){
         if(kept.isAssignableFrom(entityClass)) return false;
      }
      return true;
   }
   
   static boolean sendsNow(double differenceSq, double verticalChange, int ticksSinceSent, boolean atRest){
      if(differenceSq >= thresholdSq && (Math.abs(verticalChange) >= threshold || ticksSinceSent >= interval))
         return true;
      // Vanilla's own rule: a mob that has come to rest is told so whatever the size of the change
      return atRest;
   }
   
   // Zero has vanilla skip this one. It keeps comparing against the last one sent, so what is skipped adds up
   public static double filter(Entity entity, double differenceSq, double verticalChange, int ticksSinceSent){
      if(differenceSq <= 1.0E-7 || !isThinnedType(entity)) return differenceSq;
      Mob mob = (Mob) entity;
      boolean exempt = entity.isVehicle() || mob.isFallFlying();
      MobVelocityStats.record(differenceSq, exempt);
      if(exempt || !Features.THIN_MOB_VELOCITY.isActive()){
         return differenceSq;
      }
      if(sendsNow(differenceSq, verticalChange, ticksSinceSent, entity.getDeltaMovement().lengthSqr() == 0.0)){
         return differenceSq;
      }
      MobVelocityStats.heldBack();
      return 0.0;
   }
}

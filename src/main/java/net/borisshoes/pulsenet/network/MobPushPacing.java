package net.borisshoes.pulsenet.network;

import net.borisshoes.pulsenet.feature.Features;
import net.borisshoes.pulsenet.network.probe.MobVelocityStats;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

public class MobPushPacing {
   
   public static boolean keepsOwnPace(Entity pushed, Entity one, Entity other){
      if(!Features.PACE_PUSHED_MOBS.isActive()) return false;
      if(pushed.level().isClientSide()) return false;
      if(one instanceof Player || other instanceof Player) return false;
      return MobVelocity.isThinnedType(pushed);
   }
   
   public static void paced(){
      MobVelocityStats.pushPaced();
   }
}

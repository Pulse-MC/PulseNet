package net.borisshoes.pulsenet.mixins;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.borisshoes.pulsenet.network.MobVelocity;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerEntity.class)
public abstract class ServerEntityMixin {
   
   @Shadow
   @Final
   private Entity entity;
   
   @Shadow
   private Vec3 lastSentMovement;
   
   @Shadow
   private int tickCount;
   
   @Unique
   private int pulsenet$velocitySentAt;
   
   // Nothing is redirected, so VMP's replaced tracker loop is not in the way
   @ModifyExpressionValue(method = "sendChanges",
         at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;distanceToSqr(Lnet/minecraft/world/phys/Vec3;)D"),
         require = 0, expect = 1)
   private double pulsenet$thinMobVelocity(double differenceSq){
      double verticalChange = this.entity.getDeltaMovement().y - this.lastSentMovement.y;
      double result = MobVelocity.filter(this.entity, differenceSq, verticalChange, this.tickCount - this.pulsenet$velocitySentAt);
      if(result > 0.0){
         // Anything over nothing gets past vanilla's own test, or is the mob coming to rest
         this.pulsenet$velocitySentAt = this.tickCount;
      }
      return result;
   }
}

package net.borisshoes.pulsenet.mixins;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.borisshoes.pulsenet.network.MobPushPacing;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Entity.class)
public abstract class EntityMixin {
   
   // push(x, y, z) also asks for a sync at once: that is undone unless something had already asked
   @WrapOperation(method = "push(Lnet/minecraft/world/entity/Entity;)V",
         at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;push(DDD)V"),
         require = 0, expect = 2)
   private void pulsenet$pacePushedMob(Entity pushed, double x, double y, double z, Operation<Void> original, @Local(argsOnly = true) Entity other){
      boolean asked = pushed.needsSync;
      original.call(pushed, x, y, z);
      if(!asked && MobPushPacing.keepsOwnPace(pushed, (Entity) (Object) this, other)){
         pushed.needsSync = false;
         MobPushPacing.paced();
      }
   }
}

package net.borisshoes.pulsenet.mixins.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.borisshoes.pulsenet.network.probe.ClientProbe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleGroup;
import net.minecraft.network.PacketProcessor;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public class MinecraftMixin {
   
   @Shadow
   public @Nullable ClientLevel level;
   
   @Shadow
   @Final
   public ParticleEngine particleEngine;
   
   @Inject(method = "runTick", at = @At("HEAD"), require = 0, expect = 1)
   private void pulsenet$frameStart(boolean advanceGameTime, CallbackInfo ci){
      int particles = -1;
      if(this.level != null){
         particles = 0;
         for(ParticleGroup<?> group : ((ParticleEngineAccessor) this.particleEngine).pulsenet$getParticles().values()){
            particles += group.size();
         }
      }
      ClientProbe.INSTANCE.frameStart(System.nanoTime(), particles);
   }
   
   @WrapOperation(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/PacketProcessor;processQueuedPackets()V"), require = 0, expect = 1)
   private void pulsenet$timePacketHandling(PacketProcessor processor, Operation<Void> original){
      long start = System.nanoTime();
      try{
         original.call(processor);
      }finally{
         ClientProbe.INSTANCE.packetsHandledIn(System.nanoTime() - start);
      }
   }
}

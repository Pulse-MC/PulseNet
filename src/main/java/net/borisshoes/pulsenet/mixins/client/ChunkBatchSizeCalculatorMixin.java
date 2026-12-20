package net.borisshoes.pulsenet.mixins.client;

import net.borisshoes.pulsenet.network.probe.ClientProbe;
import net.minecraft.client.multiplayer.ChunkBatchSizeCalculator;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkBatchSizeCalculator.class)
public abstract class ChunkBatchSizeCalculatorMixin {
   
   @Shadow
   private volatile long chunkBatchStartTime;
   
   @Shadow
   public abstract float getDesiredChunksPerTick();
   
   @Unique
   private long pulsenet$batchNanos;
   
   @Inject(method = "onBatchFinished", at = @At("HEAD"), require = 0, expect = 1)
   private void pulsenet$timeBatch(int batchSize, CallbackInfo ci){
      this.pulsenet$batchNanos = Util.getNanos() - this.chunkBatchStartTime;
   }
   
   @Inject(method = "onBatchFinished", at = @At("TAIL"), require = 0, expect = 1)
   private void pulsenet$recordBatch(int batchSize, CallbackInfo ci){
      if(batchSize > 0){
         ClientProbe.INSTANCE.recordChunkBatch(batchSize, this.pulsenet$batchNanos, this.getDesiredChunksPerTick());
      }
   }
}

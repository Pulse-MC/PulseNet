package net.borisshoes.pulsenet.mixins;

import net.borisshoes.pulsenet.accessors.ConnectionAccessor;
import net.borisshoes.pulsenet.accessors.ListenerAccessor;
import net.borisshoes.pulsenet.network.probe.ConnectionProbe;
import net.minecraft.network.protocol.game.ServerboundChunkBatchReceivedPacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public class ServerGamePacketListenerImplMixin {
   
   // The connection flushes straight after ticking its listener, in the middle of the server tick
   @Inject(method = "tick", at = @At("RETURN"), require = 0, expect = 1)
   private void pulsenet$sendRunBeforeTheTickFlush(CallbackInfo ci){
      ((ListenerAccessor) this).pulsenet$sendParticleRun();
   }
   
   @Inject(method = "handleChunkBatchReceived", at = @At("TAIL"), require = 0, expect = 1)
   private void pulsenet$recordChunkAck(ServerboundChunkBatchReceivedPacket packet, CallbackInfo ci){
      ConnectionProbe probe = ((ConnectionAccessor) ((ListenerAccessor) this).pulsenet$getConnection()).pulsenet$getProbe();
      if(probe != null){
         probe.recordChunkAck(packet.desiredChunksPerTick());
      }
   }
}

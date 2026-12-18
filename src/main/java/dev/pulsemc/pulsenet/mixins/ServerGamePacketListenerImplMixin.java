package dev.pulsemc.pulsenet.mixins;

import dev.pulsemc.pulsenet.network.ConnectionAccess;
import dev.pulsemc.pulsenet.network.ListenerAccess;
import dev.pulsemc.pulsenet.network.probe.ConnectionProbe;
import net.minecraft.network.protocol.game.ServerboundChunkBatchReceivedPacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public class ServerGamePacketListenerImplMixin {

   @Inject(method = "handleChunkBatchReceived", at = @At("TAIL"), require = 0)
   private void pulsenet$recordChunkAck(ServerboundChunkBatchReceivedPacket packet, CallbackInfo ci){
      ConnectionProbe probe = ((ConnectionAccess) ((ListenerAccess) this).pulsenet$getConnection()).pulsenet$getProbe();
      if(probe != null){
         probe.recordChunkAck(packet.desiredChunksPerTick());
      }
   }
}

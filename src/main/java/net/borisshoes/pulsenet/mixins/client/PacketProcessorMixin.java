package net.borisshoes.pulsenet.mixins.client;

import net.borisshoes.pulsenet.network.probe.ClientProbe;
import net.minecraft.client.Minecraft;
import net.minecraft.network.PacketProcessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// A singleplayer world has a second processor for the built-in server, which is left alone
@Mixin(PacketProcessor.class)
public class PacketProcessorMixin {
   
   @Inject(method = "processQueuedPackets", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/PacketProcessor$ListenerAndPacket;handle()V"), require = 0, expect = 1)
   private void pulsenet$countHandled(CallbackInfo ci){
      if((Object) this == Minecraft.getInstance().packetProcessor()){
         ClientProbe.INSTANCE.packetHandled();
      }
   }
}

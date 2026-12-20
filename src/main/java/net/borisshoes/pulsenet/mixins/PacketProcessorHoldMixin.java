package net.borisshoes.pulsenet.mixins;

import net.borisshoes.pulsenet.network.FlushHold;
import net.minecraft.network.PacketProcessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PacketProcessor.class)
public class PacketProcessorHoldMixin {
   
   @Inject(method = "processQueuedPackets", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/PacketProcessor$ListenerAndPacket;handle()V", shift = At.Shift.AFTER), require = 0, expect = 1)
   private void pulsenet$afterEachPacket(CallbackInfo ci){
      FlushHold.afterPacketHandled();
   }
}

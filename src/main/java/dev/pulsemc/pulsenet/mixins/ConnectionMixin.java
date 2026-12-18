package dev.pulsemc.pulsenet.mixins;

import dev.pulsemc.pulsenet.PulseConfig;
import dev.pulsemc.pulsenet.network.ConnectionAccess;
import dev.pulsemc.pulsenet.network.probe.ConnectionProbe;
import dev.pulsemc.pulsenet.network.probe.PacketProbe;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Connection.class)
public abstract class ConnectionMixin implements ConnectionAccess {

   @Shadow
   private Channel channel;

   @Shadow
   @Final
   private PacketFlow receiving;

   @Unique
   private @Nullable ConnectionProbe pulsenet$probe;

   @Inject(method = "channelActive", at = @At("TAIL"))
   private void pulsenet$installProbe(ChannelHandlerContext ctx, CallbackInfo ci){
      if(this.receiving == PacketFlow.SERVERBOUND && PulseConfig.get().getBoolean(PulseConfig.PROBE_ENABLED)){
         this.pulsenet$probe = PacketProbe.install(this.channel);
      }
   }

   // The three hooks below count the work vanilla hands to the event loop from other threads.
   // They only measure, so they must never stop a server from starting if vanilla changes.

   @Inject(method = "sendPacket", at = @At("HEAD"), require = 0)
   private void pulsenet$countSendTask(CallbackInfo ci){
      pulsenet$countOffLoopTask();
   }

   @Inject(method = "flush", at = @At("HEAD"), require = 0)
   private void pulsenet$countFlushTask(CallbackInfo ci){
      pulsenet$countOffLoopTask();
   }

   @Inject(method = "tick", at = @At(value = "INVOKE", target = "Lio/netty/channel/Channel;flush()Lio/netty/channel/Channel;"), require = 0)
   private void pulsenet$countTickFlushTask(CallbackInfo ci){
      pulsenet$countOffLoopTask();
   }

   @Unique
   private void pulsenet$countOffLoopTask(){
      if(this.pulsenet$probe != null && !this.channel.eventLoop().inEventLoop()){
         this.pulsenet$probe.recordOffLoopTask();
      }
   }

   @Override
   public @Nullable ConnectionProbe pulsenet$getProbe(){
      return this.pulsenet$probe;
   }
}

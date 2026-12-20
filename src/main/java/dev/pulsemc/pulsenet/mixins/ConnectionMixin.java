package dev.pulsemc.pulsenet.mixins;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.pulsemc.pulsenet.PulseConfig;
import dev.pulsemc.pulsenet.PulseNet;
import dev.pulsemc.pulsenet.accessors.ConnectionAccessor;
import dev.pulsemc.pulsenet.feature.Features;
import dev.pulsemc.pulsenet.network.NetworkThreads;
import dev.pulsemc.pulsenet.network.probe.ClientProbe;
import dev.pulsemc.pulsenet.network.probe.ClientWireHandler;
import dev.pulsemc.pulsenet.network.probe.ConnectionProbe;
import dev.pulsemc.pulsenet.network.probe.PacketProbe;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundBuffer;
import io.netty.channel.EventLoop;
import io.netty.util.concurrent.AbstractEventExecutor;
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
public abstract class ConnectionMixin implements ConnectionAccessor {
   
   @Shadow
   private Channel channel;
   
   @Shadow
   @Final
   private PacketFlow receiving;
   
   @Unique
   private @Nullable ConnectionProbe pulsenet$probe;
   
   @Unique
   private volatile int pulsenet$clientProtocol;
   
   @Unique
   private volatile boolean pulsenet$benchAllowed;
   
   @Inject(method = "channelActive", at = @At("TAIL"))
   private void pulsenet$installProbe(ChannelHandlerContext ctx, CallbackInfo ci){
      if(this.receiving == PacketFlow.SERVERBOUND){
         EventLoop loop = this.channel.eventLoop();
         NetworkThreads.connected(loop);
         this.channel.closeFuture().addListener(closed -> NetworkThreads.disconnected(loop));
      }
      if(this.receiving == PacketFlow.SERVERBOUND && PulseNet.CONFIG.getBoolean(PulseConfig.PROBE_ENABLED)){
         this.pulsenet$probe = PacketProbe.install(this.channel);
      }else if(this.receiving == PacketFlow.CLIENTBOUND){
         // The client probe costs next to nothing, so it is always on
         this.channel.attr(ClientProbe.KEY).set(Boolean.TRUE);
         this.channel.pipeline().addFirst(ClientWireHandler.NAME, new ClientWireHandler(ClientProbe.INSTANCE));
      }
   }
   
   // The count hooks only measure, so they must never stop a server from starting if vanilla changes
   
   @Inject(method = "sendPacket", at = @At("HEAD"), require = 0, expect = 1)
   private void pulsenet$countSendTask(CallbackInfo ci){
      pulsenet$countOffLoopTask();
   }
   
   // No wake-up until the flush that follows, same order. VMP wraps this too, so the feature gives way to it
   @WrapOperation(method = "sendPacket", at = @At(value = "INVOKE", target = "Lio/netty/channel/EventLoop;execute(Ljava/lang/Runnable;)V"), require = 0, expect = 1)
   private void pulsenet$submitWithoutWaking(EventLoop loop, Runnable task, Operation<Void> original, @Local(argsOnly = true) boolean flush){
      if(!flush && this.receiving == PacketFlow.SERVERBOUND && Features.LAZY_PACKET_SUBMISSION.isActive() && loop instanceof AbstractEventExecutor executor){
         executor.lazyExecute(task);
      }else{
         original.call(loop, task);
      }
   }
   
   @Inject(method = "flush", at = @At("HEAD"), require = 0, expect = 1)
   private void pulsenet$countFlushTask(CallbackInfo ci){
      pulsenet$countOffLoopTask();
      pulsenet$noteFlushRequested();
   }
   
   @Inject(method = "tick", at = @At(value = "INVOKE", target = "Lio/netty/channel/Channel;flush()Lio/netty/channel/Channel;"), require = 0, expect = 1)
   private void pulsenet$countTickFlushTask(CallbackInfo ci){
      pulsenet$countOffLoopTask();
      pulsenet$noteFlushRequested();
   }
   
   @Unique
   private void pulsenet$noteFlushRequested(){
      if(this.pulsenet$probe != null && !this.channel.eventLoop().inEventLoop()){
         this.pulsenet$probe.recordFlushRequested();
      }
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
   
   @Override
   public @Nullable Channel pulsenet$getChannel(){
      return this.channel;
   }
   
   @Override
   public int pulsenet$getClientProtocol(){
      return this.pulsenet$clientProtocol;
   }
   
   @Override
   public void pulsenet$setClientProtocol(int version){
      this.pulsenet$clientProtocol = version;
   }
   
   @Override
   public boolean pulsenet$isBenchAllowed(){
      return this.pulsenet$benchAllowed;
   }
   
   @Override
   public void pulsenet$setBenchAllowed(boolean allowed){
      this.pulsenet$benchAllowed = allowed;
   }
   
   @Override
   public long pulsenet$getPendingWriteBytes(){
      Channel channel = this.channel;
      if(channel == null) return 0;
      ChannelOutboundBuffer buffer = channel.unsafe().outboundBuffer();
      return buffer == null ? 0 : buffer.totalPendingWriteBytes();
   }
}

package net.borisshoes.pulsenet.mixins;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.embedded.EmbeddedChannel;
import net.borisshoes.pulsenet.accessors.ConnectionAccessor;
import net.borisshoes.pulsenet.accessors.ListenerAccessor;
import net.borisshoes.pulsenet.feature.Features;
import net.borisshoes.pulsenet.network.ParticleGate;
import net.borisshoes.pulsenet.network.probe.ConnectionProbe;
import net.borisshoes.pulsenet.network.probe.PacketSources;
import net.borisshoes.pulsenet.network.probe.ParticleStats;
import net.borisshoes.pulsenet.network.protocol.ParticleRunPayload;
import net.borisshoes.pulsenet.network.protocol.PulseProtocol;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class ServerCommonPacketListenerImplMixin implements ListenerAccessor {
   
   @Shadow
   @Final
   protected Connection connection;
   
   @Shadow
   @Final
   protected MinecraftServer server;
   
   @Shadow
   private volatile boolean suspendFlushingOnServerThread;
   
   // Server thread only: these two and the particle run
   @Unique
   private boolean pulsenet$holding;
   @Unique
   private boolean pulsenet$heldSend;
   @Unique
   private @Nullable List<ClientboundLevelParticlesPacket> pulsenet$particleRun;
   // Only the server thread writes, whichever thread sends reads
   @Unique
   private volatile int pulsenet$backedUpTicks;
   
   @Override
   public Connection pulsenet$getConnection(){
      return this.connection;
   }
   
   @Override
   public void pulsenet$sendParticleRun(){
      List<ClientboundLevelParticlesPacket> run = this.pulsenet$particleRun;
      if(run == null) return;
      this.pulsenet$particleRun = null;
      Packet<?> packet;
      if(run.size() == 1){
         packet = run.getFirst();
      }else{
         packet = new ClientboundCustomPayloadPacket(ParticleRunPayload.of(run));
         ParticleStats.runSent(run.size());
      }
      // Straight to the connection: these packets have been through send and its hooks. A flush always follows
      ConnectionProbe probe = ((ConnectionAccessor) this.connection).pulsenet$getProbe();
      if(probe != null){
         probe.recordSend(packet, false, true);
      }
      if(this.pulsenet$holding){
         this.pulsenet$heldSend = true;
      }
      this.connection.send(packet, null, false);
   }
   
   @Unique
   private boolean pulsenet$gathersRuns(){
      return Features.MERGE_PARTICLE_RUNS.isActive()
            && ((ConnectionAccessor) this.connection).pulsenet$getClientProtocol() >= PulseProtocol.PARTICLE_RUNS_SINCE;
   }
   
   @Inject(method = "resumeFlushing", at = @At("HEAD"), require = 0, expect = 1)
   private void pulsenet$sendRunBeforeResuming(CallbackInfo ci){
      pulsenet$sendParticleRun();
   }
   
   @Override
   public void pulsenet$sampleBacklog(long pendingBytes, long thresholdBytes){
      if(pendingBytes > thresholdBytes){
         if(this.pulsenet$backedUpTicks < ParticleGate.SHED_AFTER_TICKS){
            this.pulsenet$backedUpTicks++;
         }
      }else{
         this.pulsenet$backedUpTicks = 0;
      }
   }
   
   @Override
   public boolean pulsenet$isBackedUp(){
      return this.pulsenet$backedUpTicks >= ParticleGate.SHED_AFTER_TICKS;
   }
   
   @Override
   public boolean pulsenet$beginHold(){
      if(this.suspendFlushingOnServerThread) return false;
      this.suspendFlushingOnServerThread = true;
      this.pulsenet$holding = true;
      this.pulsenet$heldSend = false;
      return true;
   }
   
   @Override
   public boolean pulsenet$flushHeld(){
      pulsenet$sendParticleRun();
      if(!this.pulsenet$holding || !this.pulsenet$heldSend) return false;
      this.pulsenet$heldSend = false;
      this.connection.flushChannel();
      return true;
   }
   
   @Override
   public boolean pulsenet$endHold(){
      pulsenet$sendParticleRun();
      if(!this.pulsenet$holding) return false;
      this.pulsenet$holding = false;
      this.suspendFlushingOnServerThread = false;
      boolean flush = this.pulsenet$heldSend;
      this.pulsenet$heldSend = false;
      if(flush){
         this.connection.flushChannel();
      }
      return flush;
   }
   
   // After the mixins on send itself (Polymer's rewriting). Filter, hold or replace here, then call original
   @WrapOperation(
         method = "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;)V",
         at = @At(value = "INVOKE", target = "Lnet/minecraft/network/Connection;send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;Z)V"))
   private void pulsenet$onSend(Connection connection, Packet<?> packet, @Nullable ChannelFutureListener listener, boolean flush, Operation<Void> original){
      // A Carpet fake player's connection is an embedded channel with nobody on the other end: not traffic
      if(PacketSources.isEnabled() && !(((ConnectionAccessor) connection).pulsenet$getChannel() instanceof EmbeddedChannel)){
         // Before anything below drops or merges it
         PacketSources.onSend(packet);
      }
      if(packet instanceof ClientboundLevelParticlesPacket particles && listener == null && (Object) this instanceof ServerGamePacketListenerImpl game){
         ParticleStatus setting = game.player == null ? ParticleStatus.ALL : game.player.clientInformation().particleStatus();
         packet = ParticleGate.apply(particles, setting, pulsenet$isBackedUp());
         if(packet == null) return;
      }
      if(this.server.isSameThread()){
         if(!flush && listener == null && packet instanceof ClientboundLevelParticlesPacket particles && pulsenet$gathersRuns()){
            List<ClientboundLevelParticlesPacket> run = this.pulsenet$particleRun;
            if(run != null && (run.size() >= ParticleRunPayload.MAX_POINTS || !ParticleRunPayload.fits(run.getFirst(), particles))){
               pulsenet$sendParticleRun();
               run = null;
            }
            if(run == null){
               run = new ArrayList<>();
               this.pulsenet$particleRun = run;
            }
            run.add(particles);
            return;
         }
         pulsenet$sendParticleRun();
      }
      ConnectionProbe probe = ((ConnectionAccessor) connection).pulsenet$getProbe();
      if(probe != null){
         probe.recordSend(packet, flush, this.server.isSameThread());
      }
      // Vanilla only leaves the flush out for the server thread, so no other thread gets here with it false
      if(!flush && this.pulsenet$holding){
         this.pulsenet$heldSend = true;
      }
      original.call(connection, packet, listener, flush);
   }
}

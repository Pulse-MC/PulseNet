package net.borisshoes.pulsenet.mixins;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.borisshoes.pulsenet.feature.Feature;
import net.borisshoes.pulsenet.feature.Features;
import net.borisshoes.pulsenet.network.FlushHold;
import net.borisshoes.pulsenet.network.probe.TickStats;
import net.minecraft.network.PacketProcessor;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
   
   @Shadow
   private PlayerList playerList;
   
   @Unique
   private final FlushHold pulsenet$hold = new FlushHold();
   
   @Unique
   private long pulsenet$tickStartNanos;
   @Unique
   private long pulsenet$packetPhaseNanos;
   
   @WrapOperation(method = "processPacketsAndTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/PacketProcessor;processQueuedPackets()V"), require = 0, expect = 1)
   private void pulsenet$holdPacketPhase(PacketProcessor processor, Operation<Void> original){
      pulsenet$tickStartNanos = System.nanoTime();
      pulsenet$begin(Features.HOLD_PACKET_PHASE_FLUSHES);
      try{
         original.call(processor);
      }finally{
         pulsenet$hold.end();
         pulsenet$packetPhaseNanos = System.nanoTime() - pulsenet$tickStartNanos;
         pulsenet$begin(Features.HOLD_BEFORE_TICK_FLUSHES);
      }
   }
   
   // Vanilla's own hold starts here. Fabric's start-of-tick event fires just before, so every callback has run
   @Inject(method = "tickChildren", at = @At("HEAD"), require = 0, expect = 1)
   private void pulsenet$releaseBeforeTick(BooleanSupplier haveTime, CallbackInfo ci){
      pulsenet$hold.end();
   }
   
   // After the autosave on purpose: a hold across it would keep packets back for as long as a save takes
   @Inject(method = "tickServer", at = @At(value = "INVOKE_STRING", target = "Lnet/minecraft/util/profiling/ProfilerFiller;push(Ljava/lang/String;)V", args = "ldc=tallying"), require = 0, expect = 1)
   private void pulsenet$holdAfterTick(BooleanSupplier haveTime, CallbackInfo ci){
      pulsenet$begin(Features.HOLD_AFTER_TICK_FLUSHES);
   }
   
   // Wrapped from outside, so the hold ends after every injection at the tail of tickServer, whoever added it
   @WrapOperation(method = "processPacketsAndTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;tickServer(Ljava/util/function/BooleanSupplier;)V"), require = 0, expect = 1)
   private void pulsenet$releaseAfterTick(MinecraftServer server, BooleanSupplier haveTime, Operation<Void> original){
      try{
         original.call(server, haveTime);
      }finally{
         pulsenet$hold.end();
         if(pulsenet$tickStartNanos != 0){
            TickStats.record(pulsenet$packetPhaseNanos, System.nanoTime() - pulsenet$tickStartNanos);
            pulsenet$tickStartNanos = 0;
         }
      }
   }
   
   @Unique
   private void pulsenet$begin(Feature feature){
      if(!feature.isActive() || this.playerList == null) return;
      List<ServerPlayer> players = this.playerList.getPlayers();
      if(players.isEmpty()) return;
      List<ServerCommonPacketListenerImpl> listeners = new ArrayList<>(players.size());
      for(ServerPlayer player : players){
         if(player.connection != null){
            listeners.add(player.connection);
         }
      }
      pulsenet$hold.begin(feature, listeners);
   }
}

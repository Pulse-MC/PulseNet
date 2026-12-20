package net.borisshoes.pulsenet.client;

import net.borisshoes.pulsenet.network.protocol.BenchActionPayload;
import net.borisshoes.pulsenet.network.protocol.BenchConsentPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.ContainerInput;

// A server must not drive a client unasked: nothing runs until /pulseclient bench allow, for one connection only
public class BenchDriver {
   
   // Only used from the client's main thread
   private static boolean allowed;
   private static int ticksLeft;
   private static int entityId;
   private static BlockPos block = BlockPos.ZERO;
   private static int slot;
   
   public static boolean isAllowed(){
      return allowed;
   }
   
   public static void setAllowed(boolean allow){
      allowed = allow;
      if(!allow){
         ticksLeft = 0;
      }
      if(ClientPlayNetworking.canSend(BenchConsentPayload.TYPE)){
         ClientPlayNetworking.send(new BenchConsentPayload(allow));
      }
   }
   
   static void onJoin(){
      allowed = false;
      ticksLeft = 0;
   }
   
   static void onRequest(BenchActionPayload request){
      if(!allowed) return;
      ticksLeft = request.ticks();
      entityId = request.entityId();
      block = request.block();
      slot = request.slot();
   }
   
   static void tick(Minecraft client){
      if(ticksLeft <= 0) return;
      if(client.player == null || client.level == null || client.gameMode == null){
         ticksLeft = 0;
         return;
      }
      ticksLeft--;
      
      Entity target = client.level.getEntity(entityId);
      if(target != null){
         client.gameMode.attack(client.player, target);
      }
      if(!client.level.getBlockState(block).isAir()){
         client.gameMode.startDestroyBlock(block, Direction.UP);
      }
      client.gameMode.handleContainerInput(client.player.inventoryMenu.containerId, slot, 0, ContainerInput.PICKUP, client.player);
   }
}

package net.borisshoes.pulsenet.network;

import net.borisshoes.pulsenet.network.probe.ClientProbeSnapshot;
import net.borisshoes.pulsenet.network.protocol.ProbeReportPayload;
import net.borisshoes.pulsenet.network.protocol.ProbeRequestPayload;
import net.borisshoes.pulsenet.network.protocol.PulseProtocol;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

// Server thread only
public class ClientReports {
   
   private static final long EXPIRY_NANOS = 30_000_000_000L;
   
   private record Pending(UUID player, long askedNanos, Consumer<ClientProbeSnapshot> callback) {
   }
   
   private static final Map<Integer, Pending> PENDING = new HashMap<>();
   private static int nextId;
   
   // The callback never runs if the client does not answer
   public static boolean request(ServerPlayer player, Consumer<ClientProbeSnapshot> callback){
      if(!PulseProtocol.hasPulseNet(player)) return false;
      
      long now = System.nanoTime();
      PENDING.values().removeIf(pending -> now - pending.askedNanos() > EXPIRY_NANOS);
      int id = nextId++;
      PENDING.put(id, new Pending(player.getUUID(), now, callback));
      ServerPlayNetworking.send(player, new ProbeRequestPayload(id, false));
      return true;
   }
   
   public static int resetAll(MinecraftServer server){
      int clients = 0;
      for(ServerPlayer player : server.getPlayerList().getPlayers()){
         if(PulseProtocol.hasPulseNet(player)){
            ServerPlayNetworking.send(player, new ProbeRequestPayload(0, true));
            clients++;
         }
      }
      return clients;
   }
   
   public static void onReport(ServerPlayer player, ProbeReportPayload payload){
      Pending pending = PENDING.get(payload.requestId());
      if(pending == null || !pending.player().equals(player.getUUID())) return;
      PENDING.remove(payload.requestId());
      pending.callback().accept(payload.snapshot());
   }
}

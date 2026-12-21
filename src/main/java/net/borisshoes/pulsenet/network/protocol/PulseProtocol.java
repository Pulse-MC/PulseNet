package net.borisshoes.pulsenet.network.protocol;

import io.netty.channel.Channel;
import net.borisshoes.pulsenet.accessors.ConnectionAccessor;
import net.borisshoes.pulsenet.accessors.ListenerAccessor;
import net.borisshoes.pulsenet.network.ClientReports;
import net.borisshoes.pulsenet.network.container.PacketContainer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

// A vanilla client never registers these channels or sends a hello, so nothing here reaches it
public class PulseProtocol {
   
   // Raised whenever a payload changes shape
   public static final int VERSION = 2;
   
   public static final int PARTICLE_RUNS_SINCE = 2;
   public static final int CONTAINERS_SINCE = 2;
   
   // Run on both sides, before any connection is made
   public static void register(){
      PayloadTypeRegistry.serverboundPlay().register(HelloPayload.TYPE, HelloPayload.CODEC);
      PayloadTypeRegistry.serverboundPlay().register(ProbeReportPayload.TYPE, ProbeReportPayload.CODEC);
      PayloadTypeRegistry.serverboundPlay().register(BenchConsentPayload.TYPE, BenchConsentPayload.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(ProbeRequestPayload.TYPE, ProbeRequestPayload.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(BenchActionPayload.TYPE, BenchActionPayload.CODEC);
      PayloadTypeRegistry.clientboundPlay().register(ParticleRunPayload.TYPE, ParticleRunPayload.CODEC);
      
      ServerPlayNetworking.registerGlobalReceiver(HelloPayload.TYPE, PulseProtocol::onHello);
      ServerPlayNetworking.registerGlobalReceiver(ProbeReportPayload.TYPE, (payload, context) -> ClientReports.onReport(context.player(), payload));
      ServerPlayNetworking.registerGlobalReceiver(BenchConsentPayload.TYPE, (payload, context) -> connectionOf(context.player()).pulsenet$setBenchAllowed(payload.allowed()));
   }
   
   private static void onHello(HelloPayload payload, ServerPlayNetworking.Context context){
      ConnectionAccessor connection = connectionOf(context.player());
      int agreed = agreedVersion(payload.protocol());
      connection.pulsenet$setClientProtocol(agreed);
      Channel channel = connection.pulsenet$getChannel();
      if(agreed >= CONTAINERS_SINCE && (payload.capabilities() & HelloPayload.READS_CONTAINERS) != 0 && channel != null){
         // Pipelines are changed on their own thread
         int threshold = context.server().getCompressionThreshold();
         channel.eventLoop().execute(() -> PacketContainer.installEncoder(channel, threshold));
      }
   }
   
   static int agreedVersion(int clientVersion){
      return clientVersion < 1 ? 0 : Math.min(clientVersion, VERSION);
   }
   
   public static int clientProtocol(ServerPlayer player){
      return connectionOf(player).pulsenet$getClientProtocol();
   }
   
   public static boolean hasPulseNet(ServerPlayer player){
      return clientProtocol(player) > 0;
   }
   
   public static List<ServerPlayer> playersWithPulseNet(MinecraftServer server){
      return server.getPlayerList().getPlayers().stream().filter(PulseProtocol::hasPulseNet).toList();
   }
   
   public static boolean allowsBench(ServerPlayer player){
      return connectionOf(player).pulsenet$isBenchAllowed();
   }
   
   private static ConnectionAccessor connectionOf(ServerPlayer player){
      return (ConnectionAccessor) ((ListenerAccessor) player.connection).pulsenet$getConnection();
   }
}

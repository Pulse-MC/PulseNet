package net.borisshoes.pulsenet.client;

import io.netty.channel.Channel;
import net.borisshoes.pulsenet.accessors.ConnectionAccessor;
import net.borisshoes.pulsenet.network.container.PacketContainer;
import net.borisshoes.pulsenet.network.probe.ClientProbe;
import net.borisshoes.pulsenet.network.protocol.BenchActionPayload;
import net.borisshoes.pulsenet.network.protocol.HelloPayload;
import net.borisshoes.pulsenet.network.protocol.ParticleRunPayload;
import net.borisshoes.pulsenet.network.protocol.ProbeReportPayload;
import net.borisshoes.pulsenet.network.protocol.ProbeRequestPayload;
import net.borisshoes.pulsenet.network.protocol.PulseProtocol;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ServerboundPlayChannelEvents;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.resources.Identifier;

import java.util.List;

public class PulseNetClient implements ClientModInitializer {
   
   private static int capabilities;
   // Only touched on the client's main thread
   private static boolean saidHello;
   
   @Override
   public void onInitializeClient(){
      ClientCommandRegistrationCallback.EVENT.register(PulseClientCommands::register);
      ClientPlayConnectionEvents.JOIN.register(PulseNetClient::onJoin);
      ServerboundPlayChannelEvents.REGISTER.register(PulseNetClient::onChannelRegister);
      ClientTickEvents.END_CLIENT_TICK.register(BenchDriver::tick);
      
      ClientPlayNetworking.registerGlobalReceiver(ParticleRunPayload.TYPE, PulseNetClient::onParticleRun);
      ClientPlayNetworking.registerGlobalReceiver(ProbeRequestPayload.TYPE, PulseNetClient::onProbeRequest);
      ClientPlayNetworking.registerGlobalReceiver(BenchActionPayload.TYPE, (payload, context) -> BenchDriver.onRequest(payload));
   }
   
   private static void onJoin(ClientPacketListener listener, PacketSender sender, Minecraft client){
      ClientProbe.INSTANCE.reset();
      BenchDriver.onJoin();
      saidHello = false;
      // Before the hello, so the client is ready for whatever the server sends once it has read it
      Channel channel = ((ConnectionAccessor) listener.getConnection()).pulsenet$getChannel();
      capabilities = 0;
      if(channel != null && PacketContainer.canInstallDecoder(channel)){
         PacketContainer.installDecoder(channel);
         capabilities |= HelloPayload.READS_CONTAINERS;
      }
      sayHello(sender);
   }
   
   // The server's channel list can also arrive after joining
   private static void onChannelRegister(ClientPacketListener listener, PacketSender sender, Minecraft client, List<Identifier> channels){
      if(channels.contains(HelloPayload.TYPE.id())){
         sayHello(sender);
      }
   }
   
   private static void onParticleRun(ParticleRunPayload payload, ClientPlayNetworking.Context context){
      ClientPacketListener listener = context.client().getConnection();
      if(listener == null) return;
      for(ClientboundLevelParticlesPacket packet : payload.unpack()){
         listener.handleParticleEvent(packet);
      }
   }
   
   private static void onProbeRequest(ProbeRequestPayload payload, ClientPlayNetworking.Context context){
      if(payload.reset()){
         ClientProbe.INSTANCE.reset();
      }else{
         context.responseSender().sendPacket(new ProbeReportPayload(payload.requestId(), ClientProbe.INSTANCE.snapshot()));
      }
   }
   
   private static void sayHello(PacketSender sender){
      if(!saidHello && ClientPlayNetworking.canSend(HelloPayload.TYPE)){
         saidHello = true;
         sender.sendPacket(new HelloPayload(PulseProtocol.VERSION, capabilities));
      }
   }
}

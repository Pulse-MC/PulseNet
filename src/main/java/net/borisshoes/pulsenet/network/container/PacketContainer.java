package net.borisshoes.pulsenet.network.container;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelPipeline;
import net.borisshoes.pulsenet.PulseNet;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.PacketType;
import net.minecraft.network.protocol.common.CommonPacketTypes;
import net.minecraft.network.protocol.game.GamePacketTypes;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.resources.Identifier;

import java.util.List;

// Not installed if anything but vanilla's handlers (Krypton uses their names) sits between socket and codec
public class PacketContainer {
   
   public static final Identifier CHANNEL = PulseNet.pulseId("container");
   public static final String ENCODER_NAME = "pulsenet_container";
   public static final String DECODER_NAME = "pulsenet_uncontainer";
   
   // Well inside what one packet may be
   static final int MAX_BYTES = 128 * 1024;
   
   private static final int CUSTOM_PAYLOAD_ID = idOf(CommonPacketTypes.CLIENTBOUND_CUSTOM_PAYLOAD);
   private static final byte[] PREFIX = prefix();
   // After this packet the connection leaves the play protocol, and what follows is not ours to wrap
   private static final byte[] START_CONFIGURATION = varInt(idOf(GamePacketTypes.CLIENTBOUND_START_CONFIGURATION));
   
   private static int idOf(PacketType<?> type){
      int[] found = {-1};
      GameProtocols.CLIENTBOUND_TEMPLATE.details().listPackets((candidate, id) -> {
         if(candidate == type) found[0] = id;
      });
      if(found[0] < 0) throw new IllegalStateException(type + " is not a clientbound play packet");
      return found[0];
   }
   
   private static byte[] varInt(int value){
      FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
      buf.writeVarInt(value);
      return ByteBufUtil.getBytes(buf);
   }
   
   private static byte[] prefix(){
      FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
      buf.writeVarInt(CUSTOM_PAYLOAD_ID);
      buf.writeIdentifier(CHANNEL);
      return ByteBufUtil.getBytes(buf);
   }
   
   static void writePrefix(ByteBuf out){
      out.writeBytes(PREFIX);
   }
   
   static int prefixLength(){
      return PREFIX.length;
   }
   
   static boolean isContainer(ByteBuf frame){
      return startsWith(frame, PREFIX);
   }
   
   static boolean isStartConfiguration(ByteBuf frame){
      return startsWith(frame, START_CONFIGURATION);
   }
   
   private static boolean startsWith(ByteBuf frame, byte[] bytes){
      if(frame.readableBytes() < bytes.length) return false;
      int at = frame.readerIndex();
      for(int i = 0; i < bytes.length; i++){
         if(frame.getByte(at + i) != bytes[i]) return false;
      }
      return true;
   }
   
   // ========== Putting the handlers in ==========
   // Call on the channel's event loop
   public static boolean installEncoder(Channel channel, int threshold){
      ChannelPipeline pipeline = channel.pipeline();
      // Without compression there is nothing to gain from gathering
      if(threshold <= 0 || pipeline.get(ENCODER_NAME) != null || !onlyKnownBetween(pipeline, "prepender", "encoder", List.of("compress")))
         return false;
      pipeline.addBefore("encoder", ENCODER_NAME, new ContainerEncoder(threshold));
      return true;
   }
   
   // If false, the client must not tell the server it reads containers
   public static boolean canInstallDecoder(Channel channel){
      return onlyKnownBetween(channel.pipeline(), "splitter", "decoder", List.of("decompress", "FlowControlHandler"));
   }
   
   public static void installDecoder(Channel channel){
      ChannelPipeline pipeline = channel.pipeline();
      if(pipeline.get(DECODER_NAME) == null){
         pipeline.addBefore("decoder", DECODER_NAME, new ContainerDecoder());
      }
   }
   
   private static boolean onlyKnownBetween(ChannelPipeline pipeline, String from, String to, List<String> allowed){
      List<String> names = pipeline.names();
      int start = names.indexOf(from);
      int end = names.indexOf(to);
      if(start < 0 || end < start) return false;
      for(String name : names.subList(start + 1, end)){
         if(name.equals(ENCODER_NAME) || name.equals(DECODER_NAME)) continue;
         if(allowed.stream().noneMatch(name::startsWith)) return false;
      }
      return true;
   }
}

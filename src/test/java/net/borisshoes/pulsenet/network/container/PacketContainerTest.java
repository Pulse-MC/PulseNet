package net.borisshoes.pulsenet.network.container;

import net.borisshoes.pulsenet.PulseNet;
import net.borisshoes.pulsenet.PulseConfig;
import net.borisshoes.pulsenet.feature.Feature;
import net.borisshoes.pulsenet.feature.Features;
import net.borisshoes.pulsenet.network.probe.ContainerStats;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.DecoderException;
import net.borisshoes.borislib.config.ConfigValue;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundStartConfigurationPacket;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The small-packet container end to end: what the server's half puts on the wire, and that the
 * client's half hands the decoder exactly the packets that went in, in order.
 */
class PacketContainerTest {

   private static final int THRESHOLD = 256;

   private EmbeddedChannel server;
   private EmbeddedChannel client;

   @BeforeEach
   void setUp(){
      SharedConstants.tryDetectVersion();
      Bootstrap.bootStrap();
      setFeature(Feature.Mode.AUTO);
      ContainerStats.reset();
      server = new EmbeddedChannel(new ContainerEncoder(THRESHOLD));
      client = new EmbeddedChannel(new ContainerDecoder());
   }

   @SuppressWarnings({"unchecked", "rawtypes"})
   private static void setFeature(Feature.Mode mode){
      for(ConfigValue value : PulseNet.CONFIG.values){
         if(value.getName().equals(Features.SMALL_PACKET_CONTAINER.id())){
            value.setValue(mode);
         }
      }
   }

   /** A stand-in for one encoded packet: {@code size} bytes that say which packet they are. */
   private static ByteBuf frame(int index, int size){
      ByteBuf buf = Unpooled.buffer(size);
      for(int i = 0; i < size; i++){
         // Never starts like a container or a start-configuration packet
         buf.writeByte(i == 0 ? 0x7f : (index * 31 + i) & 0xff);
      }
      return buf;
   }

   private List<byte[]> onTheWire(){
      List<byte[]> frames = new ArrayList<>();
      ByteBuf buf;
      while((buf = server.readOutbound()) != null){
         frames.add(ByteBufUtil.getBytes(buf));
         buf.release();
      }
      return frames;
   }

   /** What the client's decoder is handed for these frames off the wire. */
   private List<byte[]> afterTheClient(List<byte[]> wire){
      List<byte[]> packets = new ArrayList<>();
      for(byte[] frame : wire){
         client.writeInbound(Unpooled.wrappedBuffer(frame));
      }
      ByteBuf buf;
      while((buf = client.readInbound()) != null){
         packets.add(ByteBufUtil.getBytes(buf));
         buf.release();
      }
      return packets;
   }

   private static void assertSameBytes(List<byte[]> expected, List<byte[]> actual){
      assertEquals(expected.size(), actual.size());
      for(int i = 0; i < expected.size(); i++){
         assertEquals(ByteBufUtil.hexDump(expected.get(i)), ByteBufUtil.hexDump(actual.get(i)), "packet " + i);
      }
   }

   @Test
   void theSmallPacketsOfAFlushGoAsOneAndComeApartUnchanged(){
      List<byte[]> sent = new ArrayList<>();
      for(int i = 0; i < 40; i++){
         ByteBuf frame = frame(i, 10 + i);
         sent.add(ByteBufUtil.getBytes(frame));
         server.write(frame);
      }
      assertNull(server.readOutbound(), "nothing goes on before the flush");
      server.flush();

      List<byte[]> wire = onTheWire();
      assertEquals(1, wire.size());
      assertTrue(wire.getFirst().length >= THRESHOLD, "large enough for the connection to compress");
      assertSameBytes(sent, afterTheClient(wire));
      assertEquals(40, ContainerStats.snapshot().packets());
   }

   @Test
   void aSmallPacketByItselfIsSentAsItIs(){
      ByteBuf frame = frame(1, 20);
      byte[] sent = ByteBufUtil.getBytes(frame);
      server.writeAndFlush(frame);

      List<byte[]> wire = onTheWire();
      assertSameBytes(List.of(sent), wire);
      assertEquals(0, ContainerStats.snapshot().containers());
   }

   @Test
   void aLargePacketGoesThroughAfterWhatWasWaitingAndBeforeWhatFollows(){
      List<byte[]> sent = new ArrayList<>();
      for(int size : new int[]{10, 12, THRESHOLD + 100, 14, 16}){
         ByteBuf frame = frame(size, size);
         sent.add(ByteBufUtil.getBytes(frame));
         server.write(frame);
      }
      server.flush();

      List<byte[]> wire = onTheWire();
      assertEquals(3, wire.size(), "a container, the large packet, a container");
      assertEquals(ByteBufUtil.hexDump(sent.get(2)), ByteBufUtil.hexDump(wire.get(1)), "the large packet is untouched");
      assertSameBytes(sent, afterTheClient(wire));
   }

   @Test
   void whoeverWaitsForAPacketToBeWrittenHearsWhenItsContainerIs(){
      ChannelPromise first = server.newPromise();
      ChannelPromise second = server.newPromise();
      server.write(frame(1, 10), first);
      server.write(frame(2, 10), second);
      assertFalse(first.isDone());

      server.flush();
      assertTrue(first.isSuccess());
      assertTrue(second.isSuccess());
      onTheWire();
   }

   @Test
   void nothingIsGatheredOnceTheConnectionLeavesThePlayProtocol(){
      RegistryFriendlyByteBuf startConfiguration = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
      GameProtocols.CLIENTBOUND_TEMPLATE.bind(RegistryFriendlyByteBuf.decorator(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY)))
            .codec().encode(startConfiguration, ClientboundStartConfigurationPacket.INSTANCE);
      byte[] startBytes = ByteBufUtil.getBytes(startConfiguration);

      server.write(frame(1, 10));
      server.write(frame(2, 10));
      server.write(startConfiguration);
      // These belong to the configuration protocol, where a play container would mean nothing
      server.write(frame(3, 10));
      server.write(frame(4, 10));
      server.flush();

      List<byte[]> wire = onTheWire();
      assertEquals(4, wire.size(), "a container, the protocol change, then each packet by itself");
      assertEquals(ByteBufUtil.hexDump(startBytes), ByteBufUtil.hexDump(wire.get(1)));
      assertEquals(10, wire.get(2).length);
      assertEquals(10, wire.get(3).length);
   }

   @Test
   void aContainerIsClosedBeforeItGrowsTooLarge(){
      int packets = PacketContainer.MAX_BYTES / 200 * 3;
      List<byte[]> sent = new ArrayList<>();
      for(int i = 0; i < packets; i++){
         ByteBuf frame = frame(i, 200);
         sent.add(ByteBufUtil.getBytes(frame));
         server.write(frame);
      }
      server.flush();

      List<byte[]> wire = onTheWire();
      assertTrue(wire.size() >= 3);
      for(byte[] frame : wire){
         assertTrue(frame.length <= PacketContainer.MAX_BYTES + 256, "a container of " + frame.length + " bytes");
      }
      assertSameBytes(sent, afterTheClient(wire));
   }

   @Test
   void switchedOffEveryPacketGoesByItself(){
      setFeature(Feature.Mode.OFF);
      for(int i = 0; i < 5; i++){
         server.write(frame(i, 10));
      }
      server.flush();

      assertEquals(5, onTheWire().size());
   }

   @Test
   void theClientPassesOnAnythingThatIsNotAContainerUntouched(){
      byte[] ordinary = ByteBufUtil.getBytes(frame(3, 50));
      assertSameBytes(List.of(ordinary), afterTheClient(List.of(ordinary)));
   }

   @Test
   void aContainerThatPromisesMoreThanItHoldsIsRefused(){
      server.write(frame(1, 10));
      server.write(frame(2, 10));
      server.flush();
      byte[] container = onTheWire().getFirst();
      byte[] cut = java.util.Arrays.copyOf(container, container.length - 4);

      assertThrows(DecoderException.class, () -> client.writeInbound(Unpooled.wrappedBuffer(cut)));
   }

   // ─── Where the two halves may go ────────────────────────────────────

   private static EmbeddedChannel pipeline(String... names){
      EmbeddedChannel channel = new EmbeddedChannel();
      for(String name : names){
         channel.pipeline().addLast(name, new ChannelHandlerAdapter() {
         });
      }
      return channel;
   }

   @Test
   void theServerHalfGoesBetweenTheCompressorAndTheEncoder(){
      EmbeddedChannel channel = pipeline("splitter", "decoder", "prepender", "compress", "encoder", "packet_handler");

      assertTrue(PacketContainer.installEncoder(channel, THRESHOLD));
      List<String> names = channel.pipeline().names();
      assertEquals(names.indexOf("compress") + 1, names.indexOf(PacketContainer.ENCODER_NAME));
      assertEquals(names.indexOf("encoder") - 1, names.indexOf(PacketContainer.ENCODER_NAME));
      assertFalse(PacketContainer.installEncoder(channel, THRESHOLD), "once is enough");
   }

   @Test
   void theServerHalfStaysOutOfAPipelineWithSomeoneElsesHandlerInThatStretch(){
      assertFalse(PacketContainer.installEncoder(pipeline("prepender", "compress", "via-encoder", "encoder"), THRESHOLD));
      assertFalse(PacketContainer.installEncoder(pipeline("prepender", "encoder"), -1), "no compression, nothing to gain");
      assertFalse(PacketContainer.installEncoder(pipeline("prepender", "compress", "outbound_config"), THRESHOLD), "not in the play protocol");
   }

   @Test
   void theClientHalfGoesStraightBeforeTheDecoderIfNothingUnknownIsInTheWay(){
      EmbeddedChannel channel = pipeline("splitter", "decompress", "FlowControlHandler#0", "decoder", "bundler");
      assertTrue(PacketContainer.canInstallDecoder(channel));
      PacketContainer.installDecoder(channel);
      List<String> names = channel.pipeline().names();
      assertEquals(names.indexOf("decoder") - 1, names.indexOf(PacketContainer.DECODER_NAME));

      assertFalse(PacketContainer.canInstallDecoder(pipeline("splitter", "decompress", "via-decoder", "decoder")));
   }
}

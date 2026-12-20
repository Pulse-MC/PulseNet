package net.borisshoes.pulsenet.network.probe;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;
import net.minecraft.SharedConstants;
import net.minecraft.network.PacketEncoder;
import net.minecraft.network.protocol.ping.ClientboundPongResponsePacket;
import net.minecraft.network.protocol.status.StatusProtocols;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConnectionProbeTest {

   private EmbeddedChannel channel;
   private ConnectionProbe probe;

   @BeforeAll
   static void bootstrap(){
      SharedConstants.tryDetectVersion();
      Bootstrap.bootStrap();
   }

   @BeforeEach
   void setUp(){
      PacketProbe.reset();
      channel = new EmbeddedChannel();
      probe = PacketProbe.install(channel);
   }
   
   @AfterEach
   void tearDown(){
      channel.finishAndReleaseAll();
   }

   private static ByteBuf frame(int size){
      return Unpooled.buffer(size).writeZero(size);
   }

   private void releaseOutbound(){
      Object message;
      while((message = channel.readOutbound()) != null){
         ReferenceCountUtil.release(message);
      }
   }

   @Test
   void countsFramesBytesAndFlushesOnTheWire(){
      channel.write(frame(10));
      channel.write(frame(5));
      channel.flush();
      releaseOutbound();

      ProbeSnapshot snapshot = PacketProbe.snapshot(probe);
      assertEquals(2, snapshot.wireFrames());
      assertEquals(15, snapshot.wireBytes());
      assertEquals(1, snapshot.flushCalls());
      assertEquals(1, snapshot.dataFlushes());
   }

   @Test
   void flushWithNothingWrittenDoesNotCountAsDataFlush(){
      channel.flush();
      channel.write(frame(1));
      channel.flush();
      channel.flush();
      releaseOutbound();

      ProbeSnapshot snapshot = PacketProbe.snapshot(probe);
      assertEquals(3, snapshot.flushCalls());
      assertEquals(1, snapshot.dataFlushes());
   }

   @Test
   void flushWaitIsMeasuredFromTheOldestUnflushedPacket() throws Exception{
      probe.recordSent();
      Thread.sleep(30);
      probe.recordSent();
      channel.write(frame(1));
      channel.flush();
      releaseOutbound();

      ProbeSnapshot snapshot = PacketProbe.snapshot(probe);
      assertTrue(snapshot.maxWaitMillis() >= 25, "waited " + snapshot.maxWaitMillis() + " ms");

      probe.recordSent();
      channel.write(frame(1));
      channel.flush();
      releaseOutbound();
      assertTrue(PacketProbe.snapshot(probe).averageWaitMillis() < snapshot.averageWaitMillis(), "the next flush starts a new wait");
   }

   @Test
   void flushDelayIsMeasuredFromTheFirstRequestToTheFlush() throws Exception{
      probe.recordFlushRequested();
      Thread.sleep(30);
      probe.recordFlushRequested();
      channel.flush();

      ProbeSnapshot snapshot = PacketProbe.snapshot(probe);
      assertEquals(1, snapshot.flushDelaySamples());
      assertTrue(snapshot.maxFlushDelayMillis() >= 25, "delayed " + snapshot.maxFlushDelayMillis() + " ms");
      assertEquals(1, snapshot.flushDelaysOfAtLeast(25));
      assertEquals(1, snapshot.flushDelaysOfAtLeast(5));
      assertEquals(0, snapshot.flushDelaysOfAtLeast(100));

      // A flush nobody asked for from another thread is not a delay
      channel.flush();
      assertEquals(1, PacketProbe.snapshot(probe).flushDelaySamples());
   }

   @Test
   void encoderMixinCountsPacketsAndTheirEncodedSize(){
      channel.pipeline().addLast(new PacketEncoder<>(StatusProtocols.CLIENTBOUND));
      channel.writeOutbound(new ClientboundPongResponsePacket(5));
      releaseOutbound();

      List<ProbeSnapshot.PacketTypeTotals> types = PacketProbe.snapshot(probe).packetTypes(true);
      assertEquals(1, types.size());
      assertEquals("ClientboundPongResponsePacket", types.getFirst().name());
      assertEquals(1, types.getFirst().count());
      assertEquals(9, types.getFirst().bytes(), "one byte of packet id and an eight byte long");
   }

   @Test
   void chunkAcksTrackLatestAndLowestRate(){
      probe.recordChunkAck(9f);
      probe.recordChunkAck(0.5f);
      probe.recordChunkAck(2f);

      ProbeSnapshot snapshot = PacketProbe.snapshot(probe);
      assertEquals(3, snapshot.chunkAcks());
      assertEquals(2f, snapshot.lastDesiredChunksPerTick());
      assertEquals(0.5f, snapshot.minDesiredChunksPerTick());
   }

   @Test
   void disconnectedConnectionsStayInTheTotalsUntilReset(){
      int connections = PacketProbe.snapshot().connections();
      channel.write(frame(7));
      channel.flush();
      releaseOutbound();
      channel.close();
      
      ProbeSnapshot closed = PacketProbe.snapshot();
      assertEquals(7, closed.wireBytes());
      assertEquals(connections, closed.connections());

      PacketProbe.reset();
      assertEquals(0, PacketProbe.snapshot().wireBytes());
   }

   @Test
   void resetStartsANewWindow(){
      channel.write(frame(7));
      channel.flush();
      releaseOutbound();
      probe.recordChunkAck(1f);

      PacketProbe.reset();

      ProbeSnapshot snapshot = PacketProbe.snapshot(probe);
      assertEquals(0, snapshot.wireBytes());
      assertEquals(0, snapshot.chunkAcks());
      assertTrue(Float.isNaN(snapshot.lastDesiredChunksPerTick()));
      assertFalse(snapshot.packetTypes(true).iterator().hasNext());
   }
}

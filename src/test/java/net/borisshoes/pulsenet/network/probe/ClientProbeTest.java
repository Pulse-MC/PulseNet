package net.borisshoes.pulsenet.network.probe;

import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientProbeTest {

   private static final long MILLI = 1_000_000L;

   private ClientProbe probe;

   @BeforeAll
   static void bootstrap(){
      SharedConstants.tryDetectVersion();
      Bootstrap.bootStrap();
   }

   @BeforeEach
   void setUp(){
      probe = new ClientProbe();
   }

   @Test
   void frameTimesComeFromTheGapsBetweenFrameStarts(){
      probe.frameStart(100 * MILLI, -1);
      probe.frameStart(105 * MILLI, -1);
      probe.frameStart(125 * MILLI, -1);
      probe.frameStart(245 * MILLI, -1);

      ClientProbeSnapshot snapshot = probe.snapshot();
      assertEquals(3, snapshot.frames(), "the first call only starts the clock");
      assertEquals(120.0, snapshot.maxFrameMillis());
      assertEquals(145.0 / 3, snapshot.averageFrameMillis(), 1e-9);
      assertArrayEquals(new long[]{1, 0, 1, 0, 0, 1}, snapshot.frameBuckets(), snapshot.frameHistogram());
   }

   @Test
   void packetHandlingIsTotalledPerFrame(){
      probe.frameStart(0, -1);
      probe.packetHandled();
      probe.packetHandled();
      probe.packetsHandledIn(2 * MILLI);
      probe.frameStart(10 * MILLI, -1);
      probe.packetHandled();
      probe.packetsHandledIn(6 * MILLI);
      probe.frameStart(20 * MILLI, -1);

      ClientProbeSnapshot snapshot = probe.snapshot();
      assertEquals(3, snapshot.packetsHandled());
      assertEquals(2, snapshot.maxPacketsInFrame());
      assertEquals(6.0, snapshot.maxHandleMillis());
      assertEquals(4.0, snapshot.averageHandleMillis(), "8 ms over two frames");
   }

   @Test
   void particlesAreOnlySampledWhileThereIsAWorld(){
      probe.frameStart(0, -1);
      probe.frameStart(10 * MILLI, 100);
      probe.frameStart(20 * MILLI, 300);

      ClientProbeSnapshot snapshot = probe.snapshot();
      assertEquals(200.0, snapshot.averageParticles());
      assertEquals(300, snapshot.maxParticles());
   }

   @Test
   void networkThreadNumbersAndPacketTypesAreCounted(){
      probe.recordRead(1000, 2 * MILLI);
      probe.recordRead(500, MILLI);
      probe.recordDecoded(new ClientboundSetTimePacket(1, Map.of()), 9);
      probe.recordDecoded(new ClientboundSetTimePacket(2, Map.of()), 9);

      ClientProbeSnapshot snapshot = probe.snapshot();
      assertEquals(2, snapshot.netReads());
      assertEquals(1500, snapshot.netBytes());
      assertEquals(3 * MILLI, snapshot.netNanos());
      assertEquals(List.of(new ClientProbeSnapshot.PacketType("ClientboundSetTimePacket", 2, 18)), snapshot.packetTypes());
      assertEquals(2, snapshot.packetsDecoded());
   }

   @Test
   void chunkBatchesKeepTotalsAndOnlyTheLatestSamples(){
      int batches = ClientProbeSnapshot.MAX_CHUNK_BATCHES + 5;
      for(int i = 0; i < batches; i++){
         probe.recordChunkBatch(4, 8 * MILLI, i == 3 ? 0.5f : 9f);
      }

      ClientProbeSnapshot snapshot = probe.snapshot();
      assertEquals(batches, snapshot.chunkBatchCount());
      assertEquals(batches * 4L, snapshot.chunkBatchChunks());
      assertEquals(2.0, snapshot.averageChunkMillis());
      assertEquals(0.5f, snapshot.minDesiredChunksPerTick(), "the lowest rate is kept even after its sample has dropped off");
      assertEquals(9f, snapshot.lastDesiredChunksPerTick());
      assertEquals(ClientProbeSnapshot.MAX_CHUNK_BATCHES, snapshot.chunkBatches().size());
   }

   @Test
   void resetStartsANewWindow(){
      probe.frameStart(0, 50);
      probe.frameStart(10 * MILLI, 50);
      probe.recordRead(10, 10);
      probe.recordChunkBatch(1, 1, 1f);
      probe.recordDecoded(new ClientboundSetTimePacket(1, Map.of()), 9);

      probe.reset();
      probe.frameStart(500 * MILLI, -1);

      ClientProbeSnapshot snapshot = probe.snapshot();
      assertEquals(0, snapshot.frames(), "the frame before the reset must not be measured against the one after");
      assertEquals(0, snapshot.netReads());
      assertEquals(0, snapshot.chunkBatchCount());
      assertEquals(0, snapshot.particleSamples());
      assertTrue(snapshot.packetTypes().isEmpty());
      assertTrue(Float.isNaN(snapshot.minDesiredChunksPerTick()));
   }

   // ─── The report as it travels to the server ─────────────────────────

   private ClientProbeSnapshot busySnapshot(){
      probe.frameStart(0, 10);
      probe.packetHandled();
      probe.packetsHandledIn(3 * MILLI);
      probe.frameStart(20 * MILLI, 4000);
      probe.recordRead(1234, 5 * MILLI);
      probe.recordDecoded(new ClientboundSetTimePacket(1, Map.of()), 9);
      probe.recordChunkBatch(9, 18 * MILLI, 3.5f);
      probe.recordChunkBatch(5, 2 * MILLI, 6.25f);
      return probe.snapshot();
   }

   @Test
   void reportSurvivesTheTripToTheServer(){
      ClientProbeSnapshot sent = busySnapshot();
      FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
      ClientProbeSnapshot.CODEC.encode(buf, sent);
      ClientProbeSnapshot received = ClientProbeSnapshot.CODEC.decode(buf);

      assertEquals(0, buf.readableBytes());
      assertArrayEquals(sent.frameBuckets(), received.frameBuckets());
      assertEquals(sent.frames(), received.frames());
      assertEquals(sent.frameNanos(), received.frameNanos());
      assertEquals(sent.handleNanos(), received.handleNanos());
      assertEquals(sent.maxPacketsInFrame(), received.maxPacketsInFrame());
      assertEquals(sent.netBytes(), received.netBytes());
      assertEquals(sent.netNanos(), received.netNanos());
      assertEquals(sent.decodedBytes(), received.decodedBytes());
      assertEquals(sent.maxParticles(), received.maxParticles());
      assertEquals(sent.particleTotal(), received.particleTotal());
      assertEquals(sent.chunkBatchNanos(), received.chunkBatchNanos());
      assertEquals(sent.minDesiredChunksPerTick(), received.minDesiredChunksPerTick());
      assertEquals(sent.chunkBatches(), received.chunkBatches());
      assertEquals(sent.packetTypes(), received.packetTypes());
      assertEquals(sent.elapsedSeconds(), received.elapsedSeconds());
   }

   @Test
   void reportWithAnOversizedListIsRefused(){
      // A client could claim any length, so the server must refuse before allocating for it
      FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
      buf.writeDouble(1);
      buf.writeVarLong(0);
      buf.writeVarLong(0);
      buf.writeVarLong(0);
      buf.writeVarInt(1_000_000);

      assertThrows(IllegalArgumentException.class, () -> ClientProbeSnapshot.CODEC.decode(buf));
   }

   @Test
   void csvHoldsTheSameSectionsAsTheReport() throws Exception{
      Path path = Files.createTempDirectory("pulsenet-client-probe").resolve("out.csv");
      busySnapshot().writeCsv(path, "label", "Tester");

      List<String> lines = Files.readAllLines(path);
      assertEquals("section,name,value", lines.getFirst());
      assertTrue(lines.contains("run,side,client"));
      assertTrue(lines.contains("run,player,Tester"));
      assertTrue(lines.contains("frames,count,1"));
      assertTrue(lines.contains("particles,max_alive,4000"));
      assertTrue(lines.contains("chunks,batches,2"));
      assertTrue(lines.contains("chunk_batch_chunks,1,5"));
      assertTrue(lines.contains("chunk_batch_millis,0,18.000"));
      assertTrue(lines.contains("packet_bytes,ClientboundSetTimePacket,9"));
   }
}

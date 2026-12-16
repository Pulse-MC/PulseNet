package dev.pulsemc.pulsenet.network;

import dev.pulsemc.pulsenet.PulseNet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundChunkBatchFinishedPacket;
import net.minecraft.network.protocol.game.ClientboundChunkBatchStartPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.network.protocol.game.ClientboundStartConfigurationPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What the client receives, and which flush delivers it. The {@code @Disabled} tests describe
 * behaviour the rework still has to fix; run them with
 * {@code gradlew test -Djunit.jupiter.conditions.deactivate=org.junit.*DisabledCondition}.
 */
class PacketOrderingTest {

   private ConnectionHarness harness;

   @BeforeEach
   void setUp() throws Exception{
      harness = new ConnectionHarness();
      ConnectionHarness.resetConfig();
   }

   @AfterEach
   void tearDown(){
      harness.close();
   }

   private static Packet<?> ordinary(long id){
      return new ClientboundSetTimePacket(id, Map.of());
   }

   private static Packet<?> payload(String channel){
      return new ClientboundCustomPayloadPacket(new DiscardedPayload(Identifier.parse(channel)));
   }

   private static Packet<?> particle(){
      return new ClientboundLevelParticlesPacket(ParticleTypes.FLAME, false, false, 0, 0, 0, 0, 0, 0, 0, 1);
   }

   private static ClientboundLevelChunkWithLightPacket chunk(){
      return ConnectionHarness.allocate(ClientboundLevelChunkWithLightPacket.class);
   }

   @SuppressWarnings("unchecked")
   private static Packet<?> bundle(){
      return new ClientboundBundlePacket(List.of((Packet) ordinary(100), (Packet) ordinary(101)));
   }

   private void sendAll(Packet<?>... packets){
      for(Packet<?> packet : packets){
         harness.listener.send(packet);
      }
   }

   // ─── Chunk batches ──────────────────────────────────────────────────

   /** The order vanilla sends a batch in, at the very end of the tick. */
   private void sendChunkBatchAndEndTick(Packet<?> finished){
      harness.listener.suspendFlushing();
      sendAll(ClientboundChunkBatchStartPacket.INSTANCE, chunk(), finished);
      harness.listener.resumeFlushing();
   }

   @Test
   void chunkBatchFinishesInTheTickItStarted() throws Exception{
      Packet<?> finished = new ClientboundChunkBatchFinishedPacket(1);
      sendChunkBatchAndEndTick(finished);

      List<Packet<?>> flushed = harness.flushedPackets();
      assertEquals(3, flushed.size());
      assertSame(ClientboundChunkBatchStartPacket.INSTANCE, flushed.getFirst());
      assertSame(finished, flushed.getLast());
      assertTrue(harness.unflushedPackets().isEmpty());
   }

   @Test
   void chunkBatchFinishedWaitsWithoutFlushOnResume() throws Exception{
      ConnectionHarness.setConfig(PulseNet.BATCHING_FLUSH_ON_RESUME, false);
      Packet<?> finished = new ClientboundChunkBatchFinishedPacket(1);
      sendChunkBatchAndEndTick(finished);

      assertTrue(harness.flushedPackets().stream().noneMatch(packet -> packet == finished),
            "without the flush, the batch only finishes once something else flushes the queue");

      harness.buffer.flush(FlushReason.TICK);
      assertSame(finished, harness.flushedPackets().getLast());
   }

   // ─── Packets that must not wait behind the queue ────────────────────

   @Test
   void terminalPacketFollowsQueuedPacketsAndIsFlushed() throws Exception{
      Packet<?> first = ordinary(1);
      Packet<?> second = ordinary(2);
      sendAll(first, second, ClientboundStartConfigurationPacket.INSTANCE);

      List<List<Packet<?>>> flushes = harness.flushes();
      assertEquals(List.of(first, second), flushes.getFirst());
      assertEquals(List.of(ClientboundStartConfigurationPacket.INSTANCE), flushes.getLast());
      assertTrue(harness.unflushedPackets().isEmpty());
   }

   @Test
   void channelRegistrationSentThroughConnectionFollowsQueuedPackets() throws Exception{
      // Fabric API sends minecraft:register straight to the connection, skipping the listener
      Packet<?> queued = ordinary(1);
      Packet<?> register = payload("minecraft:register");
      sendAll(queued);
      harness.connection.send(register, null, true);

      assertEquals(List.of(queued, register), harness.flushedPackets());
      assertTrue(harness.unflushedPackets().isEmpty());
   }

   @Test
   void channelRegistrationSentThroughListenerFollowsQueuedPackets() throws Exception{
      Packet<?> queued = ordinary(1);
      Packet<?> unregister = payload("minecraft:unregister");
      sendAll(queued, unregister);

      assertEquals(List.of(queued, unregister), harness.flushedPackets());
      assertTrue(harness.unflushedPackets().isEmpty());
   }

   @Test
   void keepAliveFollowsQueuedPacketsAndIsFlushed() throws Exception{
      Packet<?> queued = ordinary(1);
      Packet<?> keepAlive = new ClientboundKeepAlivePacket(1);
      sendAll(queued, keepAlive);

      assertEquals(List.of(queued, keepAlive), harness.flushedPackets());
      assertTrue(harness.unflushedPackets().isEmpty());
   }

   @Test
   void packetFromAnotherThreadIsFlushedImmediately() throws Exception{
      Packet<?> packet = ordinary(1);
      Thread sender = new Thread(() -> harness.listener.send(packet));
      sender.start();
      sender.join();

      assertEquals(List.of(packet), harness.flushedPackets());
   }

   // ─── Against vanilla ────────────────────────────────────────────────

   @Test
   void batchingOffBehavesLikeVanilla() throws Exception{
      ConnectionHarness.setConfig(PulseNet.BATCHING_ENABLED, false);
      Packet<?> outside = ordinary(1);
      Packet<?> first = ordinary(2);
      Packet<?> second = ordinary(3);

      sendAll(outside);
      assertEquals(List.of(List.of(outside)), harness.flushes(), "vanilla flushes outside the tick");

      harness.listener.suspendFlushing();
      sendAll(first, second);
      assertEquals(List.of(first, second), harness.unflushedPackets(), "vanilla holds packets during the tick");

      harness.listener.resumeFlushing();
      assertEquals(List.of(List.of(outside), List.of(first, second)), harness.flushes());
   }

   @Test
   void ordinaryTrafficReachesTheClientInVanillaOrder() throws Exception{
      List<Packet<?>> sent = List.of(
            ordinary(1),
            ClientboundChunkBatchStartPacket.INSTANCE,
            chunk(),
            ordinary(2),
            bundle(),
            ordinary(3),
            new ClientboundKeepAlivePacket(1),
            ordinary(4),
            new ClientboundChunkBatchFinishedPacket(1),
            ClientboundStartConfigurationPacket.INSTANCE
      );

      harness.listener.suspendFlushing();
      sent.forEach(harness.listener::send);
      harness.listener.resumeFlushing();

      assertEquals(sent, harness.flushedPackets());
      assertTrue(harness.unflushedPackets().isEmpty());
   }

   // ─── Known issues the rework still has to fix ───────────────────────

   @Disabled("Known issue: packets sent between ticks wait in the write queue until the next tick")
   @Test
   void packetSentBetweenTicksIsFlushedImmediately() throws Exception{
      Packet<?> reply = ordinary(1);
      sendAll(reply);

      assertEquals(List.of(reply), harness.flushedPackets());
   }

   @Disabled("Known issue: every bundle forces its own flush, where vanilla waits for the end of the tick")
   @Test
   void bundlesShareOneFlushPerTick() throws Exception{
      harness.listener.suspendFlushing();
      sendAll(bundle(), bundle(), bundle());
      assertTrue(harness.flushes().isEmpty(), "nothing should flush before the tick ends");

      harness.listener.resumeFlushing();
      assertEquals(1, harness.flushes().size());
   }

   @Disabled("Known issue: every chunk forces its own flush, where vanilla waits for the end of the tick")
   @Test
   void chunksShareOneFlushPerTick() throws Exception{
      harness.listener.suspendFlushing();
      sendAll(chunk(), chunk(), chunk());
      assertTrue(harness.flushes().isEmpty(), "nothing should flush before the tick ends");

      harness.listener.resumeFlushing();
      assertEquals(1, harness.flushes().size());
   }

   @Disabled("Known issue: coalesced particles and sounds jump ahead of everything else queued in the tick")
   @Test
   void particlesKeepTheirPlaceInSendOrder() throws Exception{
      Packet<?> before = ordinary(1);
      Packet<?> after = ordinary(2);
      harness.listener.suspendFlushing();
      sendAll(before, particle(), after);
      harness.listener.resumeFlushing();

      List<Packet<?>> flushed = harness.flushedPackets();
      assertSame(before, flushed.getFirst());
      assertSame(after, flushed.getLast());
   }

   @Disabled("Known issue: block updates jump ahead of everything else queued in the tick")
   @Test
   void blockUpdatesKeepTheirPlaceInSendOrder() throws Exception{
      Packet<?> before = ordinary(1);
      Packet<?> block = new ClientboundBlockUpdatePacket(BlockPos.ZERO, Blocks.STONE.defaultBlockState());
      Packet<?> after = ordinary(2);
      harness.listener.suspendFlushing();
      sendAll(before, block, after);
      harness.listener.resumeFlushing();

      assertEquals(List.of(before, block, after), harness.flushedPackets());
   }
}

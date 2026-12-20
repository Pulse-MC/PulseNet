package net.borisshoes.pulsenet.network;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.BundlePacket;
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
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What the client receives, and which flush delivers it, when no feature is switched on: exactly
 * what vanilla does. A feature that changes order or flush points fails one of these.
 */
class VanillaSendPathTest {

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

   @SuppressWarnings({"unchecked", "rawtypes"})
   private static Packet<?> bundle(long firstId){
      return new ClientboundBundlePacket(List.of((Packet) ordinary(firstId), (Packet) ordinary(firstId + 1)));
   }

   private void sendAll(Packet<?>... packets){
      for(Packet<?> packet : packets){
         harness.listener.send(packet);
      }
   }

   /** Other mods may rebuild a bundle on its way out, so bundles are compared by what is inside them. */
   private static List<Object> contents(List<? extends Packet<?>> packets){
      List<Object> contents = new ArrayList<>();
      for(Packet<?> packet : packets){
         if(packet instanceof BundlePacket<?> bundle){
            List<Object> inner = new ArrayList<>();
            bundle.subPackets().forEach(inner::add);
            contents.add(inner);
         }else{
            contents.add(packet);
         }
      }
      return contents;
   }

   // ─── Flush points ───────────────────────────────────────────────────

   @Test
   void packetSentBetweenTicksIsFlushedAtOnce() throws Exception{
      Packet<?> first = ordinary(1);
      Packet<?> second = ordinary(2);
      sendAll(first, second);

      assertEquals(List.of(List.of(first), List.of(second)), harness.flushes());
   }

   @Test
   void packetsSentDuringTheTickShareOneFlush() throws Exception{
      Packet<?> first = ordinary(1);
      Packet<?> second = ordinary(2);

      harness.listener.suspendFlushing();
      sendAll(first, second);
      assertEquals(List.of(first, second), harness.unflushedPackets(), "vanilla holds packets during the tick");

      harness.listener.resumeFlushing();
      assertEquals(List.of(List.of(first, second)), harness.flushes());
   }

   @Test
   void bundlesAndChunksWaitForTheTicksFlush() throws Exception{
      harness.listener.suspendFlushing();
      sendAll(bundle(1), chunk(), bundle(3), chunk());
      assertTrue(harness.flushes().isEmpty(), "nothing should flush before the tick ends");

      harness.listener.resumeFlushing();
      assertEquals(1, harness.flushes().size());
      assertEquals(4, harness.flushedPackets().size());
   }

   @Test
   void chunkBatchLeavesInOneFlush() throws Exception{
      // The order vanilla sends a batch in, at the very end of the tick. The client times the gap
      // between the first and last packet, so they must not be split across flushes
      Packet<?> finished = new ClientboundChunkBatchFinishedPacket(1);
      harness.listener.suspendFlushing();
      sendAll(ClientboundChunkBatchStartPacket.INSTANCE, chunk(), finished);
      harness.listener.resumeFlushing();

      List<List<Packet<?>>> flushes = harness.flushes();
      assertEquals(1, flushes.size());
      assertSame(ClientboundChunkBatchStartPacket.INSTANCE, flushes.getFirst().getFirst());
      assertSame(finished, flushes.getFirst().getLast());
   }

   @Test
   void packetFromAnotherThreadIsFlushedAtOnce() throws Exception{
      Packet<?> packet = ordinary(1);
      harness.listener.suspendFlushing();
      Thread sender = new Thread(() -> harness.listener.send(packet));
      sender.start();
      sender.join();

      assertEquals(List.of(packet), harness.flushedPackets());
   }

   // ─── Order ──────────────────────────────────────────────────────────

   @Test
   void everyPacketReachesTheClientInTheOrderItWasSent() throws Exception{
      List<Packet<?>> sent = List.of(
            ordinary(1),
            particle(),
            ordinary(2),
            new ClientboundBlockUpdatePacket(BlockPos.ZERO, Blocks.STONE.defaultBlockState()),
            ClientboundChunkBatchStartPacket.INSTANCE,
            chunk(),
            ordinary(3),
            bundle(100),
            particle(),
            new ClientboundKeepAlivePacket(1),
            ordinary(4),
            new ClientboundChunkBatchFinishedPacket(1),
            ClientboundStartConfigurationPacket.INSTANCE
      );

      harness.listener.suspendFlushing();
      sent.forEach(harness.listener::send);
      harness.listener.resumeFlushing();

      assertEquals(contents(sent), contents(harness.flushedPackets()));
      assertTrue(harness.unflushedPackets().isEmpty());
   }

   @Test
   void packetSentStraightToTheConnectionKeepsItsPlace() throws Exception{
      // Fabric API sends minecraft:register to the connection directly, skipping the listener
      Packet<?> before = ordinary(1);
      Packet<?> register = payload("minecraft:register");
      Packet<?> after = ordinary(2);

      harness.listener.suspendFlushing();
      sendAll(before);
      harness.connection.send(register, null, true);
      sendAll(after);
      harness.listener.resumeFlushing();

      assertEquals(List.of(List.of(before, register), List.of(after)), harness.flushes());
   }
}

package net.borisshoes.pulsenet.network.probe;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundChunkBatchFinishedPacket;
import net.minecraft.network.protocol.game.ClientboundChunkBatchStartPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * The counters that say whether a planned feature would have anything to work on.
 */
class SizingCountersTest {

   private static RegistryAccess registries;

   private ConnectionProbe probe;

   @BeforeAll
   static void bootstrap(){
      SharedConstants.tryDetectVersion();
      Bootstrap.bootStrap();
      registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
   }

   @BeforeEach
   void setUp(){
      probe = new ConnectionProbe();
   }

   private ProbeSnapshot snapshot(){
      ProbeSnapshot snapshot = new ProbeSnapshot();
      probe.addTo(snapshot);
      return snapshot;
   }

   private static Packet<?> ordinary(){
      return new ClientboundSetTimePacket(1, Map.of());
   }

   private static ByteBuf bytes(int size){
      return Unpooled.buffer(size).writeZero(size);
   }

   private static ClientboundLevelParticlesPacket particle(ParticleOptions options, double x, int count){
      return new ClientboundLevelParticlesPacket(options, false, false, x, 64, -3.5, 0, 0, 0, 0, count);
   }

   /** Encoded the way the real encoder does it, apart from the packet id in front. */
   private static ByteBuf encode(ClientboundLevelParticlesPacket packet){
      RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries);
      ClientboundLevelParticlesPacket.STREAM_CODEC.encode(buf, packet);
      return buf;
   }

   private void encodeParticle(ParticleOptions options, double x, int count){
      ClientboundLevelParticlesPacket packet = particle(options, x, count);
      probe.recordEncoded(packet, encode(packet));
   }

   // ─── Particle runs ──────────────────────────────────────────────────

   @Test
   void particleKeyIgnoresPositionAndNothingElse(){
      ParticleOptions blue = new DustParticleOptions(0x12ccff, 0.5f);
      ClientboundLevelParticlesPacket here = particle(blue, 1, 1);
      ClientboundLevelParticlesPacket there = particle(new DustParticleOptions(0x12ccff, 0.5f), 250.75, 1);
      ByteBuf hereBytes = encode(here);
      long key = ConnectionProbe.particleKey(hereBytes, hereBytes.readableBytes(), 1);

      ByteBuf thereBytes = encode(there);
      assertEquals(key, ConnectionProbe.particleKey(thereBytes, thereBytes.readableBytes(), 1), "only the position differs");

      for(ClientboundLevelParticlesPacket other : List.of(
            particle(new DustParticleOptions(0xa100e6, 0.5f), 1, 1),
            particle(new DustParticleOptions(0x12ccff, 0.6f), 1, 1),
            particle(ParticleTypes.FLAME, 1, 1),
            particle(blue, 1, 3),
            new ClientboundLevelParticlesPacket(blue, true, false, 1, 64, -3.5, 0, 0, 0, 0, 1),
            new ClientboundLevelParticlesPacket(blue, false, false, 1, 64, -3.5, 0.1f, 0, 0, 0, 1))){
         ByteBuf otherBytes = encode(other);
         assertNotEquals(key, ConnectionProbe.particleKey(otherBytes, otherBytes.readableBytes(), other.count()), other.toString());
      }
   }

   @Test
   void runsOfParticlesThatDifferOnlyInPositionAreMeasured(){
      ParticleOptions blue = new DustParticleOptions(0x12ccff, 0.5f);
      ParticleOptions pink = new DustParticleOptions(0xd300e6, 0.6f);
      for(int i = 0; i < 10; i++) encodeParticle(blue, i, 1);
      for(int i = 0; i < 3; i++) encodeParticle(pink, i, 1);
      probe.recordEncoded(ordinary(), bytes(9));
      encodeParticle(blue, 0, 1);
      probe.recordEncoded(ordinary(), bytes(9));

      ProbeSnapshot snapshot = snapshot();
      assertEquals(14, snapshot.particlePackets());
      assertEquals(13, snapshot.particlesInRuns(), "the lone particle is not in a run");
      assertEquals("1: 1, 2-3: 1, 4-7: 0, 8-15: 1, 16-31: 0, 32-63: 0, 64-127: 0, 128+: 0", snapshot.particleRunHistogram());
   }

   // ─── Everything else ────────────────────────────────────────────────

   @Test
   void packetsInsideAChunkBatchAreSplitIntoChunksAndTheRest(){
      Packet<?> chunk = allocate(ClientboundLevelChunkWithLightPacket.class);
      probe.recordEncoded(ordinary(), bytes(50));
      probe.recordEncoded(ClientboundChunkBatchStartPacket.INSTANCE, bytes(1));
      probe.recordEncoded(chunk, bytes(4000));
      probe.recordEncoded(ordinary(), bytes(30));
      probe.recordEncoded(ordinary(), bytes(20));
      probe.recordEncoded(chunk, bytes(6000));
      probe.recordEncoded(new ClientboundChunkBatchFinishedPacket(2), bytes(2));
      probe.recordEncoded(ordinary(), bytes(50));

      ProbeSnapshot snapshot = snapshot();
      assertEquals(10000, snapshot.batchWindowChunkBytes());
      assertEquals(2, snapshot.batchWindowOtherPackets());
      assertEquals(50, snapshot.batchWindowOtherBytes());
   }

   @Test
   void packetsBelowTheCompressionThresholdAreCounted(){
      probe.recordEncoded(ordinary(), bytes(ConnectionProbe.compressionThreshold - 1));
      probe.recordEncoded(ordinary(), bytes(ConnectionProbe.compressionThreshold));

      ProbeSnapshot snapshot = snapshot();
      assertEquals(1, snapshot.smallPackets());
      assertEquals(ConnectionProbe.compressionThreshold - 1, snapshot.smallBytes());
   }

   @Test
   void secondUpdateOfAnEntityBeforeAFlushIsARepeat(){
      probe.recordEncoded(new ClientboundSetEntityMotionPacket(7, Vec3.ZERO), bytes(10));
      probe.recordEncoded(new ClientboundSetEntityMotionPacket(8, Vec3.ZERO), bytes(10));
      probe.recordEncoded(new ClientboundSetEntityMotionPacket(7, Vec3.ZERO), bytes(10));
      assertEquals(1, snapshot().entityRepeats());

      // A flush that carried data starts a new window
      probe.recordWireWrite(30);
      probe.recordFlush();
      probe.recordEncoded(new ClientboundSetEntityMotionPacket(7, Vec3.ZERO), bytes(10));

      ProbeSnapshot snapshot = snapshot();
      assertEquals(4, snapshot.entityUpdates());
      assertEquals(1, snapshot.entityRepeats());
   }

   @Test
   @SuppressWarnings({"unchecked", "rawtypes"})
   void bundlesAndHowTheyWereFlushedAreCounted(){
      Packet<?> bundle = new ClientboundBundlePacket(List.of((Packet) ordinary(), (Packet) ordinary(), (Packet) ordinary()));
      probe.recordSend(bundle, false, true);
      probe.recordSend(bundle, false, true);
      probe.recordSend(ordinary(), true, true);
      probe.recordSend(bundle, false, true);
      probe.recordSend(ordinary(), true, false);

      ProbeSnapshot snapshot = snapshot();
      assertEquals(3, snapshot.bundlesSent());
      assertEquals(1, snapshot.bundlesAfterBundle());
      assertEquals(9, snapshot.bundleSubPackets());
      assertEquals(1, snapshot.immediateSends(), "a flush asked for from another thread is not the server thread's");
      assertEquals(1, snapshot.offThreadSends());
      assertEquals(List.of(Map.entry(ordinary().getClass().getSimpleName(), 1L)), snapshot.immediateTypes(),
            "only the server thread's own flushed send is listed by type");
   }

   @Test
   void backlogCountsTickStartsWithUnsentBytes(){
      probe.recordBacklog(0);
      probe.recordBacklog(2000);
      probe.recordBacklog(6000);

      ProbeSnapshot snapshot = snapshot();
      assertEquals(3, snapshot.backlogSamples());
      assertEquals(2, snapshot.backlogNonZero());
      assertEquals(6000, snapshot.backlogMaxBytes());
      assertEquals(4000, snapshot.averageBacklogBytes());
   }

   @Test
   void resetClearsTheSizingCounters(){
      probe.recordBacklog(500);
      probe.recordSend(ordinary(), true, true);
      encodeParticle(ParticleTypes.FLAME, 0, 1);
      probe.recordEncoded(ordinary(), bytes(9));

      probe.reset();

      ProbeSnapshot snapshot = snapshot();
      assertEquals(0, snapshot.backlogSamples());
      assertEquals(0, snapshot.immediateSends());
      assertEquals(0, snapshot.particlePackets());
      assertEquals(0, snapshot.smallPackets());
      assertEquals("1: 0, 2-3: 0, 4-7: 0, 8-15: 0, 16-31: 0, 32-63: 0, 64-127: 0, 128+: 0", snapshot.particleRunHistogram());
   }

   @SuppressWarnings("unchecked")
   private static <T> T allocate(Class<T> type){
      try{
         Field field = Unsafe.class.getDeclaredField("theUnsafe");
         field.setAccessible(true);
         return (T) ((Unsafe) field.get(null)).allocateInstance(type);
      }catch(ReflectiveOperationException e){
         throw new IllegalStateException(e);
      }
   }
}

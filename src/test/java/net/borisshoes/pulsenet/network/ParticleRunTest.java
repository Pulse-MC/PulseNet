package net.borisshoes.pulsenet.network;

import net.borisshoes.pulsenet.accessors.ConnectionAccessor;
import net.borisshoes.pulsenet.PulseNet;
import net.borisshoes.pulsenet.feature.Feature;
import net.borisshoes.pulsenet.feature.Features;
import net.borisshoes.pulsenet.network.probe.PacketProbe;
import net.borisshoes.pulsenet.network.probe.ParticleStats;
import net.borisshoes.pulsenet.network.protocol.ParticleRunPayload;
import net.borisshoes.pulsenet.network.protocol.PulseProtocol;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs of particle packets sent as one: what the packet holds, and when the listener makes one.
 */
class ParticleRunTest {

   private static final ParticleOptions RED = new DustParticleOptions(0xff2200, 1.5f);
   private static final ParticleOptions BLUE = new DustParticleOptions(0x0022ff, 1.5f);

   private ConnectionHarness harness;

   @BeforeEach
   void setUp() throws Exception{
      ConnectionHarness.resetConfig();
      PacketProbe.reset();
      harness = new ConnectionHarness();
      // A client with a PulseNet new enough to read runs
      ((ConnectionAccessor) harness.connection).pulsenet$setClientProtocol(PulseProtocol.VERSION);
   }

   @AfterEach
   void tearDown(){
      harness.close();
   }

   private static ClientboundLevelParticlesPacket dust(ParticleOptions options, double x, double y, double z){
      return new ClientboundLevelParticlesPacket(options, false, false, x, y, z, 0, 0, 0, 0, 1);
   }

   /** Points on a circle, one packet each, as BorisLib draws one. */
   private static List<ClientboundLevelParticlesPacket> circle(ParticleOptions options, int points){
      List<ClientboundLevelParticlesPacket> packets = new ArrayList<>();
      for(int i = 0; i < points; i++){
         double angle = Math.PI * 2 * i / points;
         packets.add(dust(options, 3000.5 + 4 * Math.cos(angle), 200.2, 3007.5 + 4 * Math.sin(angle)));
      }
      return packets;
   }

   private void send(List<? extends Packet<?>> packets){
      packets.forEach(harness.listener::send);
   }

   private static ParticleRunPayload run(Packet<?> packet){
      return assertInstanceOf(ParticleRunPayload.class, assertInstanceOf(ClientboundCustomPayloadPacket.class, packet).payload());
   }

   // ─── The packet itself ──────────────────────────────────────────────

   @Test
   void aRunSurvivesEncodingWithEveryPointWithinAMillimetre(){
      List<ClientboundLevelParticlesPacket> sent = circle(RED, 125);
      RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
      ParticleRunPayload.CODEC.encode(buf, ParticleRunPayload.of(sent));
      int bytes = buf.readableBytes();
      List<ClientboundLevelParticlesPacket> back = ParticleRunPayload.CODEC.decode(buf).unpack();

      assertEquals(0, buf.readableBytes());
      assertEquals(sent.size(), back.size());
      for(int i = 0; i < sent.size(); i++){
         ClientboundLevelParticlesPacket was = sent.get(i);
         ClientboundLevelParticlesPacket is = back.get(i);
         assertEquals(was.x(), is.x(), ParticleRunPayload.STEP / 2 + 1e-9);
         assertEquals(was.y(), is.y(), ParticleRunPayload.STEP / 2 + 1e-9);
         assertEquals(was.z(), is.z(), ParticleRunPayload.STEP / 2 + 1e-9);
         assertTrue(ParticleRunPayload.sameParticle(was.particle(), is.particle()));
         assertEquals(was.overrideLimiter(), is.overrideLimiter());
         assertEquals(was.alwaysShow(), is.alwaysShow());
         assertEquals(was.count(), is.count());
         assertEquals(was.xDist(), is.xDist());
         assertEquals(was.xMaxSpeed(), is.xMaxSpeed());
         assertEquals(was.randomizationType(), is.randomizationType());
      }
      assertTrue(bytes < 125 * 60 / 6, "125 points took " + bytes + " bytes, against about 7,500 as separate packets");
   }

   @Test
   void packetsFitOneRunOnlyIfTheyDifferInNothingButANearbyPosition(){
      ClientboundLevelParticlesPacket first = dust(RED, 0, 64, 0);
      assertTrue(ParticleRunPayload.fits(first, dust(new DustParticleOptions(0xff2200, 1.5f), 5, 64, -5)), "equal options need not be the same object");
      assertFalse(ParticleRunPayload.fits(first, dust(BLUE, 1, 64, 0)));
      assertFalse(ParticleRunPayload.fits(first, dust(RED, ParticleRunPayload.MAX_OFFSET + 0.01, 64, 0)), "too far to write as an offset");
      assertFalse(ParticleRunPayload.fits(first, new ClientboundLevelParticlesPacket(RED, true, false, 1, 64, 0, 0, 0, 0, 0, 1)));
      assertFalse(ParticleRunPayload.fits(first, new ClientboundLevelParticlesPacket(RED, false, false, 1, 64, 0, 0, 0, 0, 0, 5)));
      assertFalse(ParticleRunPayload.fits(first, new ClientboundLevelParticlesPacket(RED, false, false, 1, 64, 0, 0.5f, 0, 0, 0, 1)));
      assertFalse(ParticleRunPayload.fits(first, new ClientboundLevelParticlesPacket(ParticleTypes.FLAME, false, false, 1, 64, 0, 0, 0, 0, 0, 1)));
   }

   @Test
   void aPacketClaimingMorePointsThanItHoldsIsRefused(){
      RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
      ParticleRunPayload.CODEC.encode(buf, ParticleRunPayload.of(circle(RED, 3)));
      // Drop the last offset's bytes: the count now promises more than is there
      buf.writerIndex(buf.writerIndex() - 6);
      assertThrows(IllegalArgumentException.class, () -> ParticleRunPayload.CODEC.decode(buf));
   }

   // ─── When the listener makes one ────────────────────────────────────

   @Test
   void aRunOfParticlesGoesAsOnePacketAndWhatFollowsItStillFollowsIt() throws Exception{
      List<ClientboundLevelParticlesPacket> circle = circle(RED, 50);
      Packet<?> time = new ClientboundSetTimePacket(1, Map.of());
      harness.listener.suspendFlushing();
      send(circle);
      harness.listener.send(time);
      harness.listener.resumeFlushing();

      List<Packet<?>> flushed = harness.flushedPackets();
      assertEquals(2, flushed.size());
      assertEquals(50, run(flushed.get(0)).points());
      assertSame(time, flushed.get(1));
      assertEquals(1, harness.flushes().size(), "still one flush");
      assertEquals(50, ParticleStats.snapshot().packetsInRuns());
   }

   @Test
   void aChangeOfParticleStartsANewRunInTheSameOrder() throws Exception{
      harness.listener.suspendFlushing();
      send(circle(RED, 10));
      send(circle(BLUE, 20));
      send(circle(RED, 30));
      harness.listener.resumeFlushing();

      List<Packet<?>> flushed = harness.flushedPackets();
      assertEquals(List.of(10, 20, 30), flushed.stream().map(packet -> run(packet).points()).toList());
      assertSame(RED, run(flushed.get(0)).particle());
      assertSame(BLUE, run(flushed.get(1)).particle());
   }

   @Test
   void aParticleByItselfGoesAsTheOrdinaryPacket() throws Exception{
      ClientboundLevelParticlesPacket lone = dust(RED, 1, 2, 3);
      harness.listener.suspendFlushing();
      harness.listener.send(lone);
      harness.listener.resumeFlushing();

      assertEquals(List.of(lone), harness.flushedPackets());
      assertEquals(0, ParticleStats.snapshot().runsSent());
   }

   @Test
   void aRunStillGatheringGoesOutWhenVanillaFlushes() throws Exception{
      harness.listener.suspendFlushing();
      send(circle(RED, 8));
      assertTrue(harness.unflushedPackets().isEmpty(), "held back while more may come");

      harness.listener.resumeFlushing();
      assertEquals(8, run(harness.flushedPackets().getFirst()).points());
   }

   @Test
   void aRunStillGatheringGoesOutWhenAHoldEnds() throws Exception{
      FlushHold hold = new FlushHold();
      hold.begin(Features.HOLD_AFTER_TICK_FLUSHES, List.of(harness.listener));
      send(circle(RED, 8));

      assertEquals(1, hold.end(), "the run counts as something sent, so the hold flushes");
      assertEquals(8, run(harness.flushedPackets().getFirst()).points());
   }

   @Test
   void particlesThatWouldBeFlushedAtOnceAreNotKeptWaiting() throws Exception{
      // No suspension and no hold: vanilla flushes each of these as it is sent, and so do we
      List<ClientboundLevelParticlesPacket> circle = circle(RED, 5);
      send(circle);

      assertEquals(circle, harness.flushedPackets());
      assertEquals(5, harness.flushes().size());
   }

   @Test
   void aClientWithoutPulseNetOrWithAnOlderOneGetsOrdinaryPackets() throws Exception{
      for(int protocol : new int[]{0, PulseProtocol.PARTICLE_RUNS_SINCE - 1}){
         harness.close();
         harness = new ConnectionHarness();
         ((ConnectionAccessor) harness.connection).pulsenet$setClientProtocol(protocol);
         List<ClientboundLevelParticlesPacket> circle = circle(RED, 12);
         harness.listener.suspendFlushing();
         send(circle);
         harness.listener.resumeFlushing();

         assertEquals(circle, harness.flushedPackets(), "client protocol " + protocol);
      }
   }

   @Test
   void switchedOffEveryoneGetsOrdinaryPackets() throws Exception{
      ConnectionHarness.setConfig(Features.MERGE_PARTICLE_RUNS.setting(), Feature.Mode.OFF);
      List<ClientboundLevelParticlesPacket> circle = circle(RED, 12);
      harness.listener.suspendFlushing();
      send(circle);
      harness.listener.resumeFlushing();

      assertEquals(circle, harness.flushedPackets());
   }

   @Test
   void aRunLongerThanOnePacketHoldsIsSplit() throws Exception{
      List<ClientboundLevelParticlesPacket> many = new ArrayList<>();
      for(int i = 0; i < ParticleRunPayload.MAX_POINTS + 10; i++){
         many.add(dust(RED, i * 0.001, 64, 0));
      }
      harness.listener.suspendFlushing();
      send(many);
      harness.listener.resumeFlushing();

      List<Packet<?>> flushed = harness.flushedPackets();
      assertEquals(List.of(ParticleRunPayload.MAX_POINTS, 10), flushed.stream().map(packet -> run(packet).points()).toList());
   }
}

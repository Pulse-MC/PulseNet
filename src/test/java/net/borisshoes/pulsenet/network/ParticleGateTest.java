package net.borisshoes.pulsenet.network;

import net.borisshoes.pulsenet.accessors.ListenerAccessor;
import net.borisshoes.pulsenet.feature.Feature;
import net.borisshoes.pulsenet.feature.Features;
import net.borisshoes.pulsenet.network.probe.PacketProbe;
import net.borisshoes.pulsenet.network.probe.ParticleStats;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.server.level.ParticleStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The particle gate: the odds it thins with are the client's own, what it lets through is marked so
 * the client does not thin it a second time, and it leaves alone what it was not asked to touch.
 */
class ParticleGateTest {

   private static final int DRAWS = 60_000;

   private ConnectionHarness harness;

   @BeforeEach
   void setUp() throws Exception{
      ConnectionHarness.resetConfig();
      PacketProbe.reset();
      harness = new ConnectionHarness();
   }

   @AfterEach
   void tearDown(){
      harness.close();
   }

   private static ClientboundLevelParticlesPacket particle(boolean overrideLimiter, boolean alwaysShow, int count){
      return new ClientboundLevelParticlesPacket(ParticleTypes.FLAME, overrideLimiter, alwaysShow, 1.5, 64, -3.25, 0.1f, 0.2f, 0.3f, 0.05f, count);
   }

   /** The share of single particles that get through, over many draws. */
   private static double shareKept(ParticleStatus setting, boolean alwaysShow){
      Random random = new Random(42);
      ClientboundLevelParticlesPacket packet = particle(false, alwaysShow, 1);
      int kept = 0;
      for(int i = 0; i < DRAWS; i++){
         if(ParticleGate.thin(packet, setting, random) != null) kept++;
      }
      return kept / (double) DRAWS;
   }

   @Test
   void aPlayerOnAllIsSentEveryPacketUntouched(){
      ClientboundLevelParticlesPacket packet = particle(false, false, 1);
      assertSame(packet, ParticleGate.apply(packet, ParticleStatus.ALL, false));
   }

   @Test
   void decreasedKeepsTwoInThreeAsTheClientWould(){
      assertEquals(2 / 3.0, shareKept(ParticleStatus.DECREASED, false), 0.01);
      assertEquals(2 / 3.0, shareKept(ParticleStatus.DECREASED, true), 0.01);
   }

   @Test
   void minimalKeepsOneInFifteenOfWhatIsAlwaysShownAndNothingElse(){
      assertEquals(1 / 15.0, shareKept(ParticleStatus.MINIMAL, true), 0.005);
      assertEquals(0, shareKept(ParticleStatus.MINIMAL, false));
   }

   @Test
   void whatSurvivesIsMarkedSoTheClientDoesNotThinItAgain(){
      ClientboundLevelParticlesPacket packet = particle(false, true, 1);
      ClientboundLevelParticlesPacket kept = null;
      Random random = new Random(7);
      while(kept == null){
         kept = ParticleGate.thin(packet, ParticleStatus.DECREASED, random);
      }

      assertNotSame(packet, kept);
      assertTrue(kept.overrideLimiter());
      assertFalse(packet.overrideLimiter(), "the packet shared with every other viewer is not changed");
      // Everything else is as it was
      assertEquals(packet.particle(), kept.particle());
      assertEquals(packet.alwaysShow(), kept.alwaysShow());
      assertEquals(packet.x(), kept.x());
      assertEquals(packet.y(), kept.y());
      assertEquals(packet.z(), kept.z());
      assertEquals(packet.xDist(), kept.xDist());
      assertEquals(packet.yDist(), kept.yDist());
      assertEquals(packet.zDist(), kept.zDist());
      assertEquals(packet.xMaxSpeed(), kept.xMaxSpeed());
      assertEquals(packet.count(), kept.count());
      assertEquals(packet.randomizationType(), kept.randomizationType());
   }

   @Test
   void aPacketOfManyParticlesIsThinnedParticleByParticle(){
      ClientboundLevelParticlesPacket packet = particle(false, false, 30);
      Random random = new Random(3);
      long total = 0;
      int packets = 2000;
      for(int i = 0; i < packets; i++){
         ClientboundLevelParticlesPacket kept = ParticleGate.thin(packet, ParticleStatus.DECREASED, random);
         assertNotNull(kept, "thirty particles all being dropped at once is a one in 10^14 event");
         assertTrue(kept.count() >= 1 && kept.count() <= 30);
         total += kept.count();
      }
      assertEquals(20.0, total / (double) packets, 0.3);
   }

   @Test
   void aCountOfZeroStaysZeroBecauseItMeansOneParticleWithAnExactVelocity(){
      ClientboundLevelParticlesPacket packet = particle(false, false, 0);
      Random random = new Random(11);
      ClientboundLevelParticlesPacket kept = null;
      while(kept == null){
         kept = ParticleGate.thin(packet, ParticleStatus.DECREASED, random);
      }
      assertEquals(0, kept.count());
   }

   @Test
   void aPacketSentToOverrideTheLimiterIsNeverTouched(){
      ClientboundLevelParticlesPacket forced = particle(true, false, 1);
      for(int i = 0; i < 200; i++){
         assertSame(forced, ParticleGate.apply(forced, ParticleStatus.MINIMAL, true), "not thinned and not shed");
      }

      // Some particle types override the limiter by themselves
      ParticleOptions builtIn = BuiltInRegistries.PARTICLE_TYPE.stream()
            .filter(type -> type instanceof SimpleParticleType && type.getOverrideLimiter())
            .map(type -> (ParticleOptions) type).findFirst().orElseThrow();
      ClientboundLevelParticlesPacket packet = new ClientboundLevelParticlesPacket(builtIn, false, false, 0, 0, 0, 0, 0, 0, 0, 1);
      for(int i = 0; i < 200; i++){
         assertSame(packet, ParticleGate.apply(packet, ParticleStatus.MINIMAL, true));
      }
   }

   @Test
   void switchedOffTheFilterSendsEverything(){
      ConnectionHarness.setConfig(Features.PARTICLE_SETTING_FILTER.setting(), Feature.Mode.OFF);
      ClientboundLevelParticlesPacket packet = particle(false, false, 1);
      for(int i = 0; i < 200; i++){
         assertSame(packet, ParticleGate.apply(packet, ParticleStatus.MINIMAL, false));
      }
   }

   // ─── Shedding, on the real listener ─────────────────────────────────

   private void backedUpFor(int ticks){
      for(int i = 0; i < ticks; i++){
         ((ListenerAccessor) harness.listener).pulsenet$sampleBacklog(ParticleGate.shedThresholdBytes() + 1, ParticleGate.shedThresholdBytes());
      }
   }

   @Test
   void aConnectionHasToStayBackedUpForSeveralTicksBeforeAnythingIsShed() throws Exception{
      backedUpFor(ParticleGate.SHED_AFTER_TICKS - 1);
      assertFalse(((ListenerAccessor) harness.listener).pulsenet$isBackedUp(), "one busy tick is not a slow link");
      harness.listener.send(particle(false, false, 1));
      assertEquals(1, harness.flushedPackets().size());

      backedUpFor(1);
      assertTrue(((ListenerAccessor) harness.listener).pulsenet$isBackedUp());
   }

   @Test
   void aBackedUpConnectionIsSentNoParticlesButEverythingElse() throws Exception{
      backedUpFor(ParticleGate.SHED_AFTER_TICKS);

      Packet<?> time = new ClientboundSetTimePacket(1, Map.of());
      ClientboundLevelParticlesPacket forced = particle(true, false, 1);
      harness.listener.send(particle(false, false, 1));
      harness.listener.send(time);
      harness.listener.send(particle(false, true, 5));
      harness.listener.send(forced);

      assertEquals(java.util.List.of(time, forced), harness.flushedPackets());
      assertEquals(2, ParticleStats.snapshot().shedForBacklog());
   }

   @Test
   void particlesComeBackAsSoonAsTheConnectionHasCaughtUp() throws Exception{
      backedUpFor(ParticleGate.SHED_AFTER_TICKS);
      ((ListenerAccessor) harness.listener).pulsenet$sampleBacklog(0, ParticleGate.shedThresholdBytes());

      ClientboundLevelParticlesPacket packet = particle(false, false, 1);
      harness.listener.send(packet);
      assertEquals(java.util.List.of(packet), harness.flushedPackets());
   }

   @Test
   void switchedOffNothingIsShed() throws Exception{
      ConnectionHarness.setConfig(Features.SHED_PARTICLES_WHEN_BACKED_UP.setting(), Feature.Mode.OFF);
      backedUpFor(ParticleGate.SHED_AFTER_TICKS);

      ClientboundLevelParticlesPacket packet = particle(false, false, 1);
      harness.listener.send(packet);
      assertEquals(java.util.List.of(packet), harness.flushedPackets());
   }
}

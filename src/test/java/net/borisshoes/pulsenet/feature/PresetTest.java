package net.borisshoes.pulsenet.feature;

import net.borisshoes.pulsenet.PulseNet;
import net.borisshoes.pulsenet.PulseConfig;
import net.borisshoes.pulsenet.feature.Feature.Impact;
import net.borisshoes.pulsenet.feature.Feature.Mode;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PresetTest {

   private static Feature feature(String id, Mode mode, Impact impact){
      return new Feature(id, mode, List.of(), modId -> false, null, impact);
   }

   /** Every setting at its default, whatever an earlier test or run left behind. */
   @BeforeEach
   @AfterEach
   void asANewInstall() throws IOException{
      SharedConstants.tryDetectVersion();
      Bootstrap.bootStrap();
      Files.deleteIfExists(FabricLoader.getInstance().getConfigDir().resolve(PulseConfig.CONFIG_NAME));
      PulseNet.CONFIG.read();
   }

   private static Set<String> running(Preset preset){
      return Features.all().stream().filter(feature -> preset.modeFor(feature) != Mode.OFF).map(Feature::id).collect(Collectors.toSet());
   }

   // ─── Which feature is in which ──────────────────────────────────────

   /** Written out, so that moving a feature between presets is a decision and not a side effect. */
   @Test
   void minimalImpactIsTheFeaturesAPlayerCannotNotice(){
      assertEquals(Set.of("lazyPacketSubmission", "holdPacketPhaseFlushes", "holdBeforeTickFlushes", "holdAfterTickFlushes",
            "particleSettingFilter", "mergeParticleRuns", "smallPacketContainer", "networkThreadPerPlayer"), running(Preset.MINIMAL_IMPACT));
   }

   @Test
   void maxPerformanceAddsTheOnesAPlayerMight(){
      Set<String> added = running(Preset.MAX_PERFORMANCE);
      added.removeAll(running(Preset.MINIMAL_IMPACT));
      assertEquals(Set.of("shedParticlesWhenBackedUp", "thinMobVelocity", "pacePushedMobs"), added);
      assertEquals(Features.all().size(), running(Preset.MAX_PERFORMANCE).size(), "every feature runs");
   }

   @Test
   void allDisabledRunsNothing(){
      assertTrue(running(Preset.ALL_DISABLED).isEmpty());
   }

   @Test
   void aNewInstallIsOnMaxPerformance(){
      java.util.Objects.requireNonNull(PulseNet.CONFIG);
      for(Feature feature : Features.all()){
         assertEquals(Preset.MAX_PERFORMANCE.modeFor(feature), feature.mode(), feature.id());
      }
      assertEquals(Preset.MAX_PERFORMANCE, Preset.current(Features.all()));
   }

   // ─── The rule ───────────────────────────────────────────────────────

   @Test
   void aFeatureThatRunsIsPutOnAutoSoThatItStillGivesWay(){
      Feature invisible = feature("a", Mode.OFF, Impact.INVISIBLE);
      Feature slight = feature("b", Mode.OFF, Impact.SLIGHT);
      assertEquals(Mode.AUTO, Preset.MINIMAL_IMPACT.modeFor(invisible));
      assertEquals(Mode.OFF, Preset.MINIMAL_IMPACT.modeFor(slight));
      assertEquals(Mode.AUTO, Preset.MAX_PERFORMANCE.modeFor(slight));
      assertEquals(Mode.OFF, Preset.ALL_DISABLED.modeFor(invisible));
      assertEquals(Preset.MINIMAL_IMPACT, Preset.of(invisible));
      assertEquals(Preset.MAX_PERFORMANCE, Preset.of(slight));
   }

   @Test
   void theCurrentPresetIsFoundAndOnCountsAsAuto(){
      List<Feature> minimal = List.of(feature("a", Mode.ON, Impact.INVISIBLE), feature("b", Mode.OFF, Impact.SLIGHT));
      assertEquals(Preset.MINIMAL_IMPACT, Preset.current(minimal));
      assertEquals(Preset.MAX_PERFORMANCE, Preset.current(List.of(feature("a", Mode.AUTO, Impact.INVISIBLE), feature("b", Mode.AUTO, Impact.SLIGHT))));
      assertEquals(Preset.ALL_DISABLED, Preset.current(List.of(feature("a", Mode.OFF, Impact.INVISIBLE), feature("b", Mode.OFF, Impact.SLIGHT))));
      assertNull(Preset.current(List.of(feature("a", Mode.OFF, Impact.INVISIBLE), feature("b", Mode.AUTO, Impact.SLIGHT))), "set one by one");
   }

   @Test
   void presetsAreFoundByName(){
      assertEquals(Preset.MAX_PERFORMANCE, Preset.byId("maxperformance"));
      assertNull(Preset.byId("fastest"));
   }

   // ─── Loading one ────────────────────────────────────────────────────

   @Test
   void loadingAPresetSwitchesTheFeaturesAndSaysWhichChanged(){
      assertTrue(PulseConfig.load(Preset.MAX_PERFORMANCE, false).isEmpty(), "a new install is on it already");

      List<PulseConfig.PresetChange> toMinimal = PulseConfig.load(Preset.MINIMAL_IMPACT, false);
      assertEquals(Set.of("shedParticlesWhenBackedUp", "thinMobVelocity", "pacePushedMobs"),
            toMinimal.stream().map(change -> change.feature().id()).collect(Collectors.toSet()));
      assertFalse(Features.THIN_MOB_VELOCITY.isActive());
      assertTrue(Features.LAZY_PACKET_SUBMISSION.isActive());

      List<PulseConfig.PresetChange> toMax = PulseConfig.load(Preset.MAX_PERFORMANCE, false);
      assertEquals(3, toMax.size());
      assertTrue(Features.THIN_MOB_VELOCITY.isActive());
      assertTrue(Features.PACE_PUSHED_MOBS.isActive());
      assertEquals(Preset.MAX_PERFORMANCE, Preset.current(Features.all()));
      assertTrue(PulseConfig.load(Preset.MAX_PERFORMANCE, false).isEmpty(), "loading it again changes nothing");

      List<PulseConfig.PresetChange> toNone = PulseConfig.load(Preset.ALL_DISABLED, false);
      assertEquals(Features.all().size(), toNone.size());
      for(Feature feature : Features.all()){
         assertFalse(feature.isActive(), feature.id());
      }

      PulseConfig.load(Preset.MINIMAL_IMPACT, false);
      assertTrue(Features.LAZY_PACKET_SUBMISSION.isActive());
      assertFalse(Features.THIN_MOB_VELOCITY.isActive());
      assertFalse(Features.SHED_PARTICLES_WHEN_BACKED_UP.isActive());
   }
}

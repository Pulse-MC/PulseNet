package net.borisshoes.pulsenet.feature;

import net.borisshoes.pulsenet.PulseConfig;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class Features {
   
   private static final List<Feature> ALL = new ArrayList<>();
   
   public static final Feature LAZY_PACKET_SUBMISSION = register("lazyPacketSubmission", Feature.Impact.INVISIBLE, null, "vmp");
   
   // The holds need lazy submission: without it every held packet is a wake-up the server thread pays for
   public static final Feature HOLD_PACKET_PHASE_FLUSHES = register("holdPacketPhaseFlushes", Feature.Impact.INVISIBLE, LAZY_PACKET_SUBMISSION);
   
   public static final Feature HOLD_BEFORE_TICK_FLUSHES = register("holdBeforeTickFlushes", Feature.Impact.INVISIBLE, LAZY_PACKET_SUBMISSION);
   
   public static final Feature HOLD_AFTER_TICK_FLUSHES = register("holdAfterTickFlushes", Feature.Impact.INVISIBLE, LAZY_PACKET_SUBMISSION);
   
   // Auto for every feature is the maxPerformance preset
   private static Feature register(String id, Feature.Impact impact, @Nullable Feature needs, String... givesWayTo){
      Feature feature = new Feature(id, Feature.Mode.AUTO, List.of(givesWayTo), FabricLoader.getInstance()::isModLoaded, needs, impact);
      PulseConfig.registerConfigSetting(feature.setting());
      ALL.add(feature);
      return feature;
   }
   
   public static final Feature PARTICLE_SETTING_FILTER = register("particleSettingFilter", Feature.Impact.INVISIBLE, null);
   
   public static final Feature SHED_PARTICLES_WHEN_BACKED_UP = register("shedParticlesWhenBackedUp", Feature.Impact.SLIGHT, null);
   
   public static final Feature MERGE_PARTICLE_RUNS = register("mergeParticleRuns", Feature.Impact.INVISIBLE, null);
   
   public static final Feature SMALL_PACKET_CONTAINER = register("smallPacketContainer", Feature.Impact.INVISIBLE, null);
   
   public static final Feature THIN_MOB_VELOCITY = register("thinMobVelocity", Feature.Impact.SLIGHT, null);
   
   public static final Feature NETWORK_THREAD_PER_PLAYER = register("networkThreadPerPlayer", Feature.Impact.INVISIBLE, null);
   
   public static final Feature PACE_PUSHED_MOBS = register("pacePushedMobs", Feature.Impact.SLIGHT, null);
   
   public static void bootstrap(){
   }
   
   public static List<Feature> all(){
      return Collections.unmodifiableList(ALL);
   }
}

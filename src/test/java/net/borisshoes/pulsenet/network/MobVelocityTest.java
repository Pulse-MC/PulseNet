package net.borisshoes.pulsenet.network;

import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.animal.squid.GlowSquid;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MobVelocityTest {
   
   private static Identifier vanilla(String path){
      return Identifier.withDefaultNamespace(path);
   }
   
   @BeforeAll
   static void bootstrap(){
      SharedConstants.tryDetectVersion();
      Bootstrap.bootStrap();
   }
   
   @BeforeEach
   @AfterEach
   void defaults(){
      MobVelocity.setThresholdThousandths(MobVelocity.DEFAULT_THRESHOLD_THOUSANDTHS);
      MobVelocity.setInterval(MobVelocity.DEFAULT_INTERVAL_TICKS);
      MobVelocity.setAlsoThinned(List.of());
   }
   
   // ─── Which kinds ────────────────────────────────────────────────────
   
   @Test
   void ordinaryVanillaMobsAreThinned(){
      assertTrue(MobVelocity.thins(vanilla("cow"), Cow.class));
      assertTrue(MobVelocity.thins(vanilla("chicken"), Chicken.class));
      assertTrue(MobVelocity.thins(vanilla("zombie"), Zombie.class));
   }
   
   @Test
   void mobsWhoseLooksDependOnVelocityAreNot(){
      assertFalse(MobVelocity.thins(vanilla("iron_golem"), IronGolem.class));
      assertFalse(MobVelocity.thins(vanilla("glow_squid"), GlowSquid.class), "a subclass of a kept mob is kept");
      assertFalse(MobVelocity.thins(vanilla("elder_guardian"), ElderGuardian.class));
   }
   
   @Test
   void whatIsNotAMobIsNeverThinned(){
      assertFalse(MobVelocity.thins(vanilla("item"), ItemEntity.class));
      assertFalse(MobVelocity.thins(vanilla("player"), Player.class));
      assertFalse(MobVelocity.thins(vanilla("armor_stand"), ArmorStand.class));
      MobVelocity.setAlsoThinned(List.of("minecraft:item"));
      assertFalse(MobVelocity.thins(vanilla("item"), ItemEntity.class), "not even when the config names it");
   }
   
   @Test
   void aModsMobIsLeftAloneUnlessTheConfigNamesIt(){
      Identifier modded = Identifier.fromNamespaceAndPath("somemod", "woolly_cow");
      assertFalse(MobVelocity.thins(modded, Cow.class));
      MobVelocity.setAlsoThinned(List.of(" somemod:woolly_cow ", "not an id"));
      assertTrue(MobVelocity.thins(modded, Cow.class));
   }
   
   // ─── When ───────────────────────────────────────────────────────────
   
   private static double sq(double value){
      return value * value;
   }
   
   @Test
   void aSmallChangeIsNeverSent(){
      assertFalse(MobVelocity.sendsNow(sq(0.02), 0.02, 1000, false));
   }
   
   @Test
   void aPushWaitsForTheInterval(){
      // Sideways only, as one mob pushing another is
      assertFalse(MobVelocity.sendsNow(sq(0.15), 0, 1, false));
      assertFalse(MobVelocity.sendsNow(sq(0.15), 0, 9, false));
      assertTrue(MobVelocity.sendsNow(sq(0.15), 0, 10, false));
   }
   
   @Test
   void aJumpOrAFallIsSentAtOnce(){
      assertTrue(MobVelocity.sendsNow(sq(0.42), 0.42, 1, false));
      assertTrue(MobVelocity.sendsNow(sq(0.08), -0.08, 1, false));
   }
   
   @Test
   void comingToRestIsSentAtOnce(){
      assertTrue(MobVelocity.sendsNow(sq(0.01), 0, 1, true));
   }
   
   @Test
   void theSettingsMoveTheLines(){
      MobVelocity.setThresholdThousandths(200);
      assertFalse(MobVelocity.sendsNow(sq(0.15), 0, 1000, false));
      MobVelocity.setThresholdThousandths(50);
      MobVelocity.setInterval(40);
      assertFalse(MobVelocity.sendsNow(sq(0.15), 0, 39, false));
      assertTrue(MobVelocity.sendsNow(sq(0.15), 0, 40, false));
   }
}

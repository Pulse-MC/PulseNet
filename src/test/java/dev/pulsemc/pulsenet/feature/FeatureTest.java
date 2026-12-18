package dev.pulsemc.pulsenet.feature;

import dev.pulsemc.pulsenet.feature.Feature.Mode;
import dev.pulsemc.pulsenet.feature.Feature.State;
import net.borisshoes.borislib.config.ConfigValue;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FeatureTest {

   private static final List<String> RIVALS = List.of("first_rival", "second_rival");

   @Test
   void autoRunsWhenNoRivalIsLoaded(){
      assertEquals(new State(true, null), Feature.resolve(Mode.AUTO, RIVALS, modId -> false));
   }

   @Test
   void autoGivesWayToALoadedRivalAndNamesIt(){
      assertEquals(new State(false, "second_rival"), Feature.resolve(Mode.AUTO, RIVALS, "second_rival"::equals));
   }

   @Test
   void onRunsEvenNextToARival(){
      assertEquals(new State(true, null), Feature.resolve(Mode.ON, RIVALS, modId -> true));
   }

   @Test
   void offNeverRunsAndBlamesNoMod(){
      assertEquals(new State(false, null), Feature.resolve(Mode.OFF, RIVALS, modId -> true));
   }

   @Test
   @SuppressWarnings("unchecked")
   void changingTheSettingChangesTheFeatureAtOnce(){
      Set<String> loaded = new HashSet<>();
      Feature feature = new Feature("testFeature", Mode.AUTO, RIVALS, loaded::contains);
      ConfigValue<Mode> value = (ConfigValue<Mode>) feature.setting().makeConfigValue();
      assertTrue(feature.isActive());

      // Which mods are loaded cannot change while the game runs, so it is only looked at when the setting is applied
      loaded.add("first_rival");
      value.setValue(Mode.AUTO);
      assertFalse(feature.isActive());
      assertEquals("first_rival", feature.state().givesWayTo());

      value.setValue(Mode.ON);
      assertTrue(feature.isActive());

      value.setValue(Mode.OFF);
      assertFalse(feature.isActive());
      assertEquals(Mode.OFF, feature.mode());
   }
}

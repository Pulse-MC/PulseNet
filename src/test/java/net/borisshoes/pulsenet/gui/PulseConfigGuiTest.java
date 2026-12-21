package net.borisshoes.pulsenet.gui;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.borisshoes.borislib.config.ConfigValue;
import net.borisshoes.pulsenet.PulseNet;
import net.borisshoes.pulsenet.feature.Preset;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PulseConfigGuiTest {
   
   @Test
   void tooltipTextIsBrokenBetweenWordsAtTheWidth(){
      assertEquals(List.of("one two", "three four", "five"), PulseConfigGui.wrap("one two three four five", 10));
      assertEquals(List.of("short"), PulseConfigGui.wrap("short", 46));
      assertTrue(PulseConfigGui.wrap("", 46).isEmpty());
   }
   
   @Test
   void aWordLongerThanTheWidthGetsALineOfItsOwn(){
      assertEquals(List.of("a", "extraordinarily", "b"), PulseConfigGui.wrap("a extraordinarily b", 6));
   }
   
   @Test
   @SuppressWarnings("rawtypes")
   void everyButtonHasANameAndAShortDescription() throws Exception{
      JsonObject lang;
      try(Reader reader = new InputStreamReader(PulseNet.class.getResourceAsStream("/assets/pulsenet/lang/en_us.json"), StandardCharsets.UTF_8)){
         lang = JsonParser.parseReader(reader).getAsJsonObject();
      }
      List<String> ids = new ArrayList<>();
      // Features are config values too
      for(ConfigValue value : PulseNet.CONFIG.values) ids.add(value.getName());
      for(Preset preset : Preset.values()) ids.add(preset.id());
      assertEquals(22, ids.size());
      for(String id : ids){
         assertNotNull(lang.get("gui.pulsenet.name." + id), id + " has no name");
         assertNotNull(lang.get("gui.pulsenet.desc." + id), id + " has no description");
         int length = lang.get("gui.pulsenet.desc." + id).getAsString().length();
         assertTrue(length <= 80, id + "'s description is " + length + " characters, and a tooltip wants 80 at most");
      }
   }
}

package net.borisshoes.pulsenet.gui;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
}

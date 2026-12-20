package net.borisshoes.pulsenet.network;

import net.borisshoes.pulsenet.feature.Feature;
import net.borisshoes.pulsenet.feature.Features;
import net.borisshoes.pulsenet.network.probe.HoldStats;
import net.borisshoes.pulsenet.network.probe.PacketProbe;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The flush hold on the real listener and connection: what it holds, when it lets go, and that it
 * changes nothing it was not asked to.
 */
class FlushHoldTest {
   
   private static final Feature FEATURE = Features.HOLD_AFTER_TICK_FLUSHES;
   
   private ConnectionHarness harness;
   private final FlushHold hold = new FlushHold();
   
   @BeforeEach
   void setUp() throws Exception{
      ConnectionHarness.resetConfig();
      harness = new ConnectionHarness();
   }
   
   @AfterEach
   void tearDown(){
      harness.close();
   }
   
   private static Packet<?> packet(int index){
      return new ClientboundSetTimePacket(index, Map.of());
   }
   
   private List<Packet<?>> send(int from, int count){
      List<Packet<?>> sent = new ArrayList<>();
      for(int i = from; i < from + count; i++){
         Packet<?> packet = packet(i);
         harness.listener.send(packet);
         sent.add(packet);
      }
      return sent;
   }
   
   private long flushCalls() throws Exception{
      harness.sync();
      return PacketProbe.snapshot(harness.probe()).flushCalls();
   }
   
   @Test
   void withoutAHoldEverySendIsItsOwnFlush() throws Exception{
      // What vanilla does outside its tick, and what the hold is there to change
      List<Packet<?>> sent = send(0, 5);
      
      assertEquals(5, harness.flushes().size());
      assertEquals(sent, harness.flushedPackets());
   }
   
   @Test
   void heldSendsLeaveInOneFlushInTheOrderTheyWereSent() throws Exception{
      hold.begin(FEATURE, List.of(harness.listener));
      List<Packet<?>> sent = send(0, 20);
      assertEquals(sent, harness.unflushedPackets(), "nothing leaves while the hold lasts");
      assertTrue(harness.flushes().isEmpty());
      
      assertEquals(1, hold.end());
      
      assertEquals(List.of(sent), harness.flushes());
      assertTrue(harness.unflushedPackets().isEmpty());
   }
   
   @Test
   void aLongHoldLetsGoOfWhatItHasAndCarriesOnHolding() throws Exception{
      hold.begin(FEATURE, List.of(harness.listener));
      List<Packet<?>> first = send(0, 3);
      hold.flushIfWaitingLongerThan(Long.MAX_VALUE);
      assertTrue(harness.flushes().isEmpty(), "not overdue yet");
      
      hold.flushIfWaitingLongerThan(0);
      assertEquals(List.of(first), harness.flushes());
      
      List<Packet<?>> second = send(3, 2);
      assertEquals(second, harness.unflushedPackets(), "still holding");
      assertEquals(2, hold.end(), "the early flush and the last one");
      assertEquals(List.of(first, second), harness.flushes());
   }
   
   @Test
   void theCheckBetweenPacketsOnlyAnswersToTheThreadThatOpenedTheHold() throws Exception{
      hold.begin(FEATURE, List.of(harness.listener));
      List<Packet<?>> sent = send(0, 3);
      Thread.sleep(5);
      
      Thread other = new Thread(FlushHold::afterPacketHandled);
      other.start();
      other.join();
      assertTrue(harness.flushes().isEmpty(), "a client's packet thread has no say in the server's hold");
      
      FlushHold.afterPacketHandled();
      assertEquals(List.of(sent), harness.flushes(), "five milliseconds is past the limit");
      hold.end();
   }
   
   @Test
   void eachHoldIsCountedWithItsFlushes() throws Exception{
      PacketProbe.reset();
      hold.begin(FEATURE, List.of(harness.listener));
      send(0, 2);
      hold.end();
      hold.begin(FEATURE, List.of(harness.listener));
      hold.end();
      
      HoldStats.Totals totals = HoldStats.snapshot().get(FEATURE.id());
      assertEquals(2, totals.holds());
      assertEquals(1, totals.flushes(), "the second hold was sent nothing and flushed nothing");
      assertTrue(totals.maxNanos() > 0);
   }
   
   @Test
   void aHoldWithNothingSentDoesNotFlush() throws Exception{
      hold.begin(FEATURE, List.of(harness.listener));
      
      assertEquals(0, hold.end());
      
      assertEquals(0, flushCalls(), "an empty hold must not cost a trip to the network thread");
   }
   
   @Test
   void afterTheHoldSendsFlushAsVanillaDoes() throws Exception{
      hold.begin(FEATURE, List.of(harness.listener));
      send(0, 3);
      hold.end();
      
      send(3, 2);
      
      assertEquals(3, harness.flushes().size(), "one flush for the hold, then one for each send after it");
   }
   
   @Test
   void aSendFromAnotherThreadFlushesAtOnceAndTakesTheHeldPacketsWithIt() throws Exception{
      hold.begin(FEATURE, List.of(harness.listener));
      List<Packet<?>> expected = new ArrayList<>(send(0, 3));
      
      Packet<?> fromElsewhere = packet(99);
      Thread other = new Thread(() -> harness.listener.send(fromElsewhere));
      other.start();
      other.join();
      expected.add(fromElsewhere);
      
      assertEquals(List.of(expected), harness.flushes(), "vanilla flushes for any thread but the server's, hold or no hold");
      hold.end();
      assertEquals(expected, harness.flushedPackets());
   }
   
   @Test
   void aSendStraightToTheConnectionFlushesTheHeldPacketsFirst() throws Exception{
      // How a disconnect is sent. It must not wait for the hold, and must not overtake what was held
      hold.begin(FEATURE, List.of(harness.listener));
      List<Packet<?>> expected = new ArrayList<>(send(0, 3));
      
      Packet<?> direct = packet(99);
      harness.connection.send(direct);
      expected.add(direct);
      
      assertEquals(List.of(expected), harness.flushes());
      hold.end();
   }
   
   @Test
   void aListenerVanillaHasSuspendedIsLeftToVanilla() throws Exception{
      harness.listener.suspendFlushing();
      hold.begin(FEATURE, List.of(harness.listener));
      List<Packet<?>> sent = send(0, 4);
      
      assertEquals(0, hold.end(), "the hold did not start this suspension and must not end it");
      assertEquals(sent, harness.unflushedPackets());
      
      harness.listener.resumeFlushing();
      assertEquals(List.of(sent), harness.flushes());
   }
   
   @Test
   void aHoldLeftOpenIsEndedByTheNextOne() throws Exception{
      hold.begin(FEATURE, List.of(harness.listener));
      List<Packet<?>> first = send(0, 2);
      
      hold.begin(FEATURE, List.of(harness.listener));
      List<Packet<?>> second = send(2, 2);
      hold.end();
      
      assertEquals(List.of(first, second), harness.flushes());
   }
   
   @Test
   void switchedOffItHoldsNothing() throws Exception{
      ConnectionHarness.setConfig(FEATURE.setting(), Feature.Mode.OFF);
      assertFalse(FEATURE.isActive());
      
      hold.begin(FEATURE, List.of(harness.listener));
      send(0, 3);
      
      assertEquals(3, harness.flushes().size(), "off has to be vanilla");
      assertEquals(0, hold.end());
   }
   
   @Test
   void withLazySubmissionOffTheHoldsSwitchThemselvesOff() throws Exception{
      ConnectionHarness.setConfig(Features.LAZY_PACKET_SUBMISSION.setting(), Feature.Mode.OFF);
      assertFalse(FEATURE.isActive());
      assertEquals("lazyPacketSubmission", FEATURE.state().needs());
      assertEquals("lazyPacketSubmission", Features.HOLD_BEFORE_TICK_FLUSHES.state().needs());
      assertEquals("lazyPacketSubmission", Features.HOLD_PACKET_PHASE_FLUSHES.state().needs());
      
      hold.begin(FEATURE, List.of(harness.listener));
      send(0, 3);
      assertEquals(3, harness.flushes().size(), "as vanilla");
      hold.end();
   }
   
   @Test
   void bothFeaturesAreOnUnlessSwitchedOff(){
      assertTrue(Features.HOLD_PACKET_PHASE_FLUSHES.isActive());
      assertTrue(Features.HOLD_AFTER_TICK_FLUSHES.isActive());
      assertTrue(Features.LAZY_PACKET_SUBMISSION.isActive());
      assertTrue(Features.HOLD_BEFORE_TICK_FLUSHES.isActive());
      assertEquals(List.of(Features.LAZY_PACKET_SUBMISSION, Features.HOLD_PACKET_PHASE_FLUSHES, Features.HOLD_BEFORE_TICK_FLUSHES, Features.HOLD_AFTER_TICK_FLUSHES,
            Features.PARTICLE_SETTING_FILTER, Features.SHED_PARTICLES_WHEN_BACKED_UP, Features.MERGE_PARTICLE_RUNS,
            Features.SMALL_PACKET_CONTAINER, Features.THIN_MOB_VELOCITY, Features.NETWORK_THREAD_PER_PLAYER, Features.PACE_PUSHED_MOBS), Features.all());
      assertEquals(List.of("vmp"), Features.LAZY_PACKET_SUBMISSION.givesWayTo());
   }
}

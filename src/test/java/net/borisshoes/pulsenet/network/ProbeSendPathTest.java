package net.borisshoes.pulsenet.network;

import net.borisshoes.pulsenet.PulseConfig;
import net.borisshoes.pulsenet.feature.Feature;
import net.borisshoes.pulsenet.feature.Features;
import net.borisshoes.pulsenet.network.probe.PacketProbe;
import net.borisshoes.pulsenet.network.probe.ProbeSnapshot;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The probe on the real send path.
 */
class ProbeSendPathTest {

   private static final int PACKETS = 50;

   private ConnectionHarness harness;

   @AfterEach
   void tearDown(){
      harness.close();
   }

   @Test
   void vanillaSubmitsOneTaskPerPacketPlusTheFlush() throws Exception{
      // The baseline lazy submission has to beat: one event-loop task for every packet
      ConnectionHarness.resetConfig();
      harness = new ConnectionHarness();
      assertNotNull(harness.probe(), "the probe is on by default");

      harness.listener.suspendFlushing();
      for(int i = 0; i < PACKETS; i++){
         harness.listener.send(new ClientboundSetTimePacket(i, Map.of()));
      }
      harness.listener.resumeFlushing();
      harness.sync();

      ProbeSnapshot snapshot = PacketProbe.snapshot(harness.probe());
      assertEquals(PACKETS + 1, snapshot.offLoopTasks());
      assertEquals(1, snapshot.dataFlushes());
   }

   @Test
   void lazySubmissionChangesNeitherTheOrderNorTheNumberOfTasks() throws Exception{
      for(Feature.Mode mode : new Feature.Mode[]{Feature.Mode.OFF, Feature.Mode.ON}){
         ConnectionHarness.resetConfig();
         ConnectionHarness.setConfig(Features.LAZY_PACKET_SUBMISSION.setting(), mode);
         harness = new ConnectionHarness();

         List<Packet<?>> sent = new ArrayList<>();
         harness.listener.suspendFlushing();
         for(int i = 0; i < PACKETS; i++){
            Packet<?> packet = new ClientboundSetTimePacket(i, Map.of());
            harness.listener.send(packet);
            sent.add(packet);
         }
         harness.listener.resumeFlushing();

         assertEquals(List.of(sent), harness.flushes(), "with lazy submission " + mode);
         assertEquals(PACKETS + 1, PacketProbe.snapshot(harness.probe()).offLoopTasks(), "with lazy submission " + mode);
         harness.close();
      }
      harness = new ConnectionHarness();
   }

   @Test
   void connectionMadeWithTheProbeOffIsNotProbed() throws Exception{
      ConnectionHarness.resetConfig();
      ConnectionHarness.setConfig(PulseConfig.PROBE_ENABLED, false);
      harness = new ConnectionHarness();

      assertNull(harness.probe());
   }
}

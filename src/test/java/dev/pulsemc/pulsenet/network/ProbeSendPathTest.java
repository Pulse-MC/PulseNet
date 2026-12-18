package dev.pulsemc.pulsenet.network;

import dev.pulsemc.pulsenet.PulseConfig;
import dev.pulsemc.pulsenet.network.probe.PacketProbe;
import dev.pulsemc.pulsenet.network.probe.ProbeSnapshot;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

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
   void connectionMadeWithTheProbeOffIsNotProbed() throws Exception{
      ConnectionHarness.resetConfig();
      ConnectionHarness.setConfig(PulseConfig.PROBE_ENABLED, false);
      harness = new ConnectionHarness();

      assertNull(harness.probe());
   }
}

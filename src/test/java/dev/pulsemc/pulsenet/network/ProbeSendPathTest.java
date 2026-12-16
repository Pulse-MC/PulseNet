package dev.pulsemc.pulsenet.network;

import dev.pulsemc.pulsenet.PulseNet;
import dev.pulsemc.pulsenet.network.probe.PacketProbe;
import dev.pulsemc.pulsenet.network.probe.ProbeSnapshot;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * The probe on the real send path. These counts are the claim the write queue makes: fewer tasks
 * handed to the event loop for the same packets. The CPU cost of those tasks still needs measuring.
 */
class ProbeSendPathTest {

   private static final int PACKETS = 50;

   private ConnectionHarness harness;

   @BeforeEach
   void setUp() throws Exception{
      harness = new ConnectionHarness();
      ConnectionHarness.resetConfig();
      assertNotNull(harness.probe(), "metrics are on by default, so the connection should be probed");
   }

   @AfterEach
   void tearDown(){
      harness.close();
   }

   private ProbeSnapshot sendTickOfPackets() throws Exception{
      harness.listener.suspendFlushing();
      for(int i = 0; i < PACKETS; i++){
         harness.listener.send(new ClientboundSetTimePacket(i, Map.of()));
      }
      harness.listener.resumeFlushing();
      harness.sync();
      return PacketProbe.snapshot(harness.probe());
   }

   @Test
   void vanillaSubmitsOneTaskPerPacketPlusTheFlush() throws Exception{
      ConnectionHarness.setConfig(PulseNet.BATCHING_ENABLED, false);

      ProbeSnapshot snapshot = sendTickOfPackets();
      assertEquals(PACKETS + 1, snapshot.offLoopTasks());
      assertEquals(1, snapshot.dataFlushes());
   }

   @Test
   void writeQueueSubmitsOneTaskPerBatchPlusVanillasFlush() throws Exception{
      ProbeSnapshot snapshot = sendTickOfPackets();
      assertEquals(2, snapshot.offLoopTasks());
      assertEquals(1, snapshot.dataFlushes());
   }
}

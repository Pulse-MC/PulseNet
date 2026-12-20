package net.borisshoes.pulsenet.network.protocol;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PulseProtocolTest {
   
   @Test
   void bothSidesSettleOnTheOlderVersion(){
      assertEquals(PulseProtocol.VERSION, PulseProtocol.agreedVersion(PulseProtocol.VERSION));
      assertEquals(PulseProtocol.VERSION, PulseProtocol.agreedVersion(PulseProtocol.VERSION + 5), "a newer client talks down to us");
      assertEquals(0, PulseProtocol.agreedVersion(0), "a client that sends nonsense counts as not having the mod");
      assertEquals(0, PulseProtocol.agreedVersion(-3));
   }
   
   @Test
   void helloAndProbeRequestSurviveEncoding(){
      FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
      HelloPayload.CODEC.encode(buf, new HelloPayload(7, HelloPayload.READS_CONTAINERS));
      assertEquals(new HelloPayload(7, HelloPayload.READS_CONTAINERS), HelloPayload.CODEC.decode(buf));
      
      ProbeRequestPayload.CODEC.encode(buf, new ProbeRequestPayload(41, true));
      assertEquals(new ProbeRequestPayload(41, true), ProbeRequestPayload.CODEC.decode(buf));
      assertEquals(0, buf.readableBytes());
   }
   
   @Test
   void benchPayloadsSurviveEncoding(){
      FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
      BenchActionPayload action = new BenchActionPayload(200, 4711, new BlockPos(3001, 200, -17), 36);
      BenchActionPayload.CODEC.encode(buf, action);
      assertEquals(action, BenchActionPayload.CODEC.decode(buf));
      
      BenchConsentPayload.CODEC.encode(buf, new BenchConsentPayload(true));
      assertEquals(new BenchConsentPayload(true), BenchConsentPayload.CODEC.decode(buf));
      assertEquals(0, buf.readableBytes());
   }
}

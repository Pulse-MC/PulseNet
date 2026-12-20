package net.borisshoes.pulsenet.network.protocol;

import net.borisshoes.pulsenet.PulseNet;
import net.borisshoes.pulsenet.network.probe.ClientProbeSnapshot;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ProbeReportPayload(int requestId, ClientProbeSnapshot snapshot) implements CustomPacketPayload {
   
   public static final Type<ProbeReportPayload> TYPE = new Type<>(PulseNet.pulseId("probe_report"));
   
   public static final StreamCodec<FriendlyByteBuf, ProbeReportPayload> CODEC = StreamCodec.composite(
         ByteBufCodecs.VAR_INT, ProbeReportPayload::requestId,
         ClientProbeSnapshot.CODEC, ProbeReportPayload::snapshot,
         ProbeReportPayload::new);
   
   @Override
   public Type<ProbeReportPayload> type(){
      return TYPE;
   }
}

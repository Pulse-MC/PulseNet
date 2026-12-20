package net.borisshoes.pulsenet.network.protocol;

import net.borisshoes.pulsenet.PulseNet;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ProbeRequestPayload(int requestId, boolean reset) implements CustomPacketPayload {
   
   public static final Type<ProbeRequestPayload> TYPE = new Type<>(PulseNet.pulseId("probe_request"));
   
   public static final StreamCodec<FriendlyByteBuf, ProbeRequestPayload> CODEC = StreamCodec.composite(
         ByteBufCodecs.VAR_INT, ProbeRequestPayload::requestId,
         ByteBufCodecs.BOOL, ProbeRequestPayload::reset,
         ProbeRequestPayload::new);
   
   @Override
   public Type<ProbeRequestPayload> type(){
      return TYPE;
   }
}

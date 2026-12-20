package net.borisshoes.pulsenet.network.protocol;

import net.borisshoes.pulsenet.PulseNet;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record BenchConsentPayload(boolean allowed) implements CustomPacketPayload {
   
   public static final Type<BenchConsentPayload> TYPE = new Type<>(PulseNet.pulseId("bench_consent"));
   
   public static final StreamCodec<FriendlyByteBuf, BenchConsentPayload> CODEC = StreamCodec.composite(
         ByteBufCodecs.BOOL, BenchConsentPayload::allowed, BenchConsentPayload::new);
   
   @Override
   public Type<BenchConsentPayload> type(){
      return TYPE;
   }
}

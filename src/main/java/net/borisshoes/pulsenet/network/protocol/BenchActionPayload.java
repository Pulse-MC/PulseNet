package net.borisshoes.pulsenet.network.protocol;

import net.borisshoes.pulsenet.PulseNet;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record BenchActionPayload(int ticks, int entityId, BlockPos block, int slot) implements CustomPacketPayload {
   
   public static final Type<BenchActionPayload> TYPE = new Type<>(PulseNet.pulseId("bench_action"));
   
   public static final StreamCodec<FriendlyByteBuf, BenchActionPayload> CODEC = StreamCodec.composite(
         ByteBufCodecs.VAR_INT, BenchActionPayload::ticks,
         ByteBufCodecs.VAR_INT, BenchActionPayload::entityId,
         BlockPos.STREAM_CODEC, BenchActionPayload::block,
         ByteBufCodecs.VAR_INT, BenchActionPayload::slot,
         BenchActionPayload::new);
   
   @Override
   public Type<BenchActionPayload> type(){
      return TYPE;
   }
}

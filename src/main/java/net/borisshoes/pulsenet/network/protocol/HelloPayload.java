package net.borisshoes.pulsenet.network.protocol;

import net.borisshoes.pulsenet.PulseNet;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

// Capabilities cover what depends on the mods installed next to PulseNet, which a version number cannot say
public record HelloPayload(int protocol, int capabilities) implements CustomPacketPayload {
   
   public static final int READS_CONTAINERS = 1;
   
   public static final Type<HelloPayload> TYPE = new Type<>(PulseNet.pulseId("hello"));
   
   public static final StreamCodec<FriendlyByteBuf, HelloPayload> CODEC = StreamCodec.composite(
         ByteBufCodecs.VAR_INT, HelloPayload::protocol,
         ByteBufCodecs.VAR_INT, HelloPayload::capabilities,
         HelloPayload::new);
   
   @Override
   public Type<HelloPayload> type(){
      return TYPE;
   }
}

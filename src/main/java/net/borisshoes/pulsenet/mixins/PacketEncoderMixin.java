package net.borisshoes.pulsenet.mixins;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import net.borisshoes.pulsenet.network.probe.ConnectionProbe;
import net.minecraft.network.PacketEncoder;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PacketEncoder.class)
public class PacketEncoderMixin {
   
   @Inject(method = "encode(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;Lio/netty/buffer/ByteBuf;)V", at = @At("TAIL"), require = 0, expect = 1)
   private void pulsenet$recordEncoded(ChannelHandlerContext ctx, Packet<?> packet, ByteBuf output, CallbackInfo ci){
      ConnectionProbe probe = ctx.channel().attr(ConnectionProbe.KEY).get();
      if(probe != null){
         probe.recordEncoded(packet, output);
      }
   }
}

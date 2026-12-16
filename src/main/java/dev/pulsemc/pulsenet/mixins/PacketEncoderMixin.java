package dev.pulsemc.pulsenet.mixins;

import dev.pulsemc.pulsenet.network.probe.ConnectionProbe;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.PacketEncoder;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Counts packets where they are encoded rather than with a pipeline handler. Bundles have been
 * split by this point, and the encoder stays in place through vanilla's protocol changes.
 */
@Mixin(PacketEncoder.class)
public class PacketEncoderMixin {

   @Inject(method = "encode(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;Lio/netty/buffer/ByteBuf;)V", at = @At("TAIL"), require = 0)
   private void pulsenet$recordEncoded(ChannelHandlerContext ctx, Packet<?> packet, ByteBuf output, CallbackInfo ci){
      ConnectionProbe probe = ctx.channel().attr(ConnectionProbe.KEY).get();
      if(probe != null){
         probe.recordEncoded(packet, output.readableBytes());
      }
   }
}

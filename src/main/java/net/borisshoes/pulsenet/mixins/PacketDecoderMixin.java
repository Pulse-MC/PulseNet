package net.borisshoes.pulsenet.mixins;

import com.llamalad7.mixinextras.sugar.Local;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import net.borisshoes.pulsenet.network.probe.ClientProbe;
import net.minecraft.network.PacketDecoder;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(PacketDecoder.class)
public class PacketDecoderMixin {
   
   @Inject(method = "decode", at = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z"), require = 0, expect = 1)
   private void pulsenet$recordDecoded(ChannelHandlerContext ctx, ByteBuf input, List<Object> out, CallbackInfo ci,
                                       @Local(ordinal = 0) int readableBytes, @Local Packet<?> packet){
      if(ctx.channel().hasAttr(ClientProbe.KEY)){
         ClientProbe.INSTANCE.recordDecoded(packet, readableBytes);
      }
   }
}

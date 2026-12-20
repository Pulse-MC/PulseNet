package net.borisshoes.pulsenet.network.container;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.VarInt;

class ContainerDecoder extends ChannelInboundHandlerAdapter {
   
   @Override
   public void channelRead(ChannelHandlerContext ctx, Object message){
      if(!(message instanceof ByteBuf frame) || !PacketContainer.isContainer(frame)){
         ctx.fireChannelRead(message);
         return;
      }
      try{
         frame.skipBytes(PacketContainer.prefixLength());
         while(frame.isReadable()){
            int length = VarInt.read(frame);
            if(length <= 0 || length > frame.readableBytes()){
               throw new DecoderException("a packet of " + length + " bytes in a container with " + frame.readableBytes() + " left");
            }
            ctx.fireChannelRead(frame.readRetainedSlice(length));
         }
      }finally{
         frame.release();
      }
   }
}

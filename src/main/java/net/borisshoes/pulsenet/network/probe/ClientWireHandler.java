package net.borisshoes.pulsenet.network.probe;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;

public class ClientWireHandler extends ChannelInboundHandlerAdapter {
   
   public static final String NAME = "pulsenet_client_probe";
   
   private final ClientProbe probe;
   
   public ClientWireHandler(ClientProbe probe){
      this.probe = probe;
   }
   
   @Override
   public void channelRead(ChannelHandlerContext ctx, Object msg){
      // In-memory connections skip the decoders, so their messages are already packets here
      int bytes = msg instanceof ByteBuf buf ? buf.readableBytes() : 0;
      long start = System.nanoTime();
      try{
         ctx.fireChannelRead(msg);
      }finally{
         probe.recordRead(bytes, System.nanoTime() - start);
      }
   }
}

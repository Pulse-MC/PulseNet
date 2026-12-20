package net.borisshoes.pulsenet.network.probe;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;

public class WireProbeHandler extends ChannelDuplexHandler {
   
   public static final String NAME = "pulsenet_wire_probe";
   
   private final ConnectionProbe probe;
   
   WireProbeHandler(ConnectionProbe probe){
      this.probe = probe;
   }
   
   @Override
   public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception{
      // In-memory connections skip the encoders, so their messages are still packets here
      probe.recordWireWrite(msg instanceof ByteBuf buf ? buf.readableBytes() : 0);
      ctx.write(msg, promise);
   }
   
   @Override
   public void flush(ChannelHandlerContext ctx) throws Exception{
      probe.recordFlush();
      ctx.flush();
   }
   
   @Override
   public void channelInactive(ChannelHandlerContext ctx) throws Exception{
      PacketProbe.retire(probe);
      ctx.fireChannelInactive();
   }
}

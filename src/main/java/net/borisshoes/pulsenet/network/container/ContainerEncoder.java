package net.borisshoes.pulsenet.network.container;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import net.borisshoes.pulsenet.feature.Features;
import net.borisshoes.pulsenet.network.probe.ContainerStats;
import net.minecraft.network.VarInt;
import org.jspecify.annotations.Nullable;

import java.nio.channels.ClosedChannelException;
import java.util.ArrayList;
import java.util.List;

// Network thread only. Larger packets go after whatever was waiting, so wire order is write order
class ContainerEncoder extends ChannelOutboundHandlerAdapter {
   
   private final int threshold;
   
   // A single small packet is sent as it is: a container is started when a second arrives
   private @Nullable ByteBuf first;
   private @Nullable ByteBuf container;
   private int packets;
   private final List<ChannelPromise> promises = new ArrayList<>();
   private boolean leftPlay;
   
   ContainerEncoder(int threshold){
      this.threshold = threshold;
   }
   
   @Override
   public void write(ChannelHandlerContext ctx, Object message, ChannelPromise promise){
      if(!(message instanceof ByteBuf frame) || leftPlay || !Features.SMALL_PACKET_CONTAINER.isActive()){
         send(ctx);
         ctx.write(message, promise);
         return;
      }
      if(PacketContainer.isStartConfiguration(frame)){
         send(ctx);
         leftPlay = true;
         ctx.write(frame, promise);
         return;
      }
      int size = frame.readableBytes();
      if(size >= threshold){
         send(ctx);
         ctx.write(frame, promise);
         return;
      }
      
      if(!promise.isVoid()){
         promises.add(promise);
      }
      packets++;
      if(packets == 1){
         first = frame;
         return;
      }
      if(container == null){
         container = ctx.alloc().buffer(1024);
         PacketContainer.writePrefix(container);
         append(container, first);
         first = null;
      }
      append(container, frame);
      if(container.readableBytes() >= PacketContainer.MAX_BYTES){
         send(ctx);
      }
   }
   
   private static void append(ByteBuf container, ByteBuf frame){
      VarInt.write(container, frame.readableBytes());
      container.writeBytes(frame);
      frame.release();
   }
   
   @Override
   public void flush(ChannelHandlerContext ctx){
      send(ctx);
      ctx.flush();
   }
   
   private void send(ChannelHandlerContext ctx){
      if(packets == 0) return;
      ByteBuf out = container != null ? container : first;
      if(container != null){
         ContainerStats.sent(packets, container.readableBytes());
      }
      container = null;
      first = null;
      packets = 0;
      
      if(promises.isEmpty()){
         ctx.write(out, ctx.voidPromise());
         return;
      }
      // Each held packet's promise completes when the container is written
      List<ChannelPromise> waiting = new ArrayList<>(promises);
      promises.clear();
      ctx.write(out).addListener(future -> {
         for(ChannelPromise each : waiting){
            if(future.isSuccess()){
               each.trySuccess();
            }else{
               each.tryFailure(future.cause());
            }
         }
      });
   }
   
   @Override
   public void handlerRemoved(ChannelHandlerContext ctx){
      if(first != null) first.release();
      if(container != null) container.release();
      first = null;
      container = null;
      packets = 0;
      // The channel went away between a write and its flush
      for(ChannelPromise promise : promises){
         promise.tryFailure(new ClosedChannelException());
      }
      promises.clear();
   }
}

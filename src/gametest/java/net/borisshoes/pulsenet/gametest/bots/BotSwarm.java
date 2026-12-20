package net.borisshoes.pulsenet.gametest.bots;

import io.netty.bootstrap.Bootstrap;
import io.netty.channel.AdaptiveRecvByteBufAllocator;
import io.netty.channel.Channel;
import io.netty.channel.FixedRecvByteBufAllocator;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.util.concurrent.DefaultThreadFactory;
import net.minecraft.network.Varint21FrameDecoder;
import net.minecraft.network.Varint21LengthFieldPrepender;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * A crowd of {@link Bot}s on their own network threads, for loading a server with more players than
 * there are people to play them.
 */
public final class BotSwarm implements AutoCloseable {

   // Named so that a profile of the server's own network threads leaves these out
   private final EventLoopGroup group = new MultiThreadIoEventLoopGroup(2, new DefaultThreadFactory("PulseNet bot", true), NioIoHandler.newFactory());
   private final List<Bot> bots = new ArrayList<>();
   private final List<Channel> channels = new ArrayList<>();
   private final List<String> failures = new CopyOnWriteArrayList<>();

   /**
    * Starts {@code count} bots connecting. They join over the next moments; see {@link #inPlay}.
    *
    * @param slow how many of them can be put on a slow link with {@link #setThrottled}
    */
   public void connect(String host, int port, int count, int slow){
      connect(host, port, count, slow, Bot.NARROW_VIEW);
   }

   /** @param viewDistance the view each of these bots asks for, in chunks. The others ask for very little */
   public void connect(String host, int port, int count, int slow, int viewDistance){
      for(int i = 0; i < count; i++){
         boolean isSlow = i < slow;
         Bot bot = new Bot((isSlow ? "SlowBot" : "Bot") + (bots.size() + 1), host, port, isSlow, viewDistance, failures::add);
         bots.add(bot);
         Bootstrap bootstrap = new Bootstrap().group(group).channel(NioSocketChannel.class)
               .option(ChannelOption.TCP_NODELAY, true)
               // Every bot asks for each read itself, so that a slow one can ask rarely
               .option(ChannelOption.AUTO_READ, false)
               .option(ChannelOption.RECVBUF_ALLOCATOR, isSlow ? new FixedRecvByteBufAllocator(Bot.SLOW_READ_BYTES).maxMessagesPerRead(1) : new AdaptiveRecvByteBufAllocator())
               .option(ChannelOption.SO_RCVBUF, isSlow ? 16 * 1024 : 1024 * 1024)
               .handler(new ChannelInitializer<>() {
                  @Override
                  protected void initChannel(Channel channel){
                     channel.pipeline()
                           .addLast("splitter", new Varint21FrameDecoder(null))
                           .addLast("prepender", new Varint21LengthFieldPrepender())
                           .addLast("bot", bot);
                  }
               });
         channels.add(bootstrap.connect(host, port).channel());
      }
   }

   public int size(){
      return bots.size();
   }

   /** How many bots have got as far as the world. */
   public int inPlay(){
      return (int) bots.stream().filter(bot -> bot.phase() == Bot.Phase.PLAY).count();
   }

   /** Why any bot gave up, in the order it happened. Empty while all is well. */
   public List<String> failures(){
      return List.copyOf(failures);
   }

   /** Puts the slow bots on their slow link, or takes them off it. */
   public void setThrottled(boolean throttled){
      bots.forEach(bot -> bot.setThrottled(throttled));
   }

   /** How many of the slow bots are still in the world. */
   public int slowInPlay(){
      return (int) bots.stream().filter(bot -> bot.isSlow() && bot.phase() == Bot.Phase.PLAY).count();
   }

   public void setSwinging(boolean swinging){
      bots.forEach(bot -> bot.setSwinging(swinging));
   }

   public long packetsRead(){
      return bots.stream().mapToLong(Bot::packetsRead).sum();
   }

   @Override
   public void close(){
      channels.forEach(Channel::close);
      group.shutdownGracefully();
   }
}

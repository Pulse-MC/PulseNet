package net.borisshoes.pulsenet.network;

import io.netty.channel.EventLoop;
import io.netty.channel.IoHandlerFactory;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.util.NettyRuntime;
import io.netty.util.concurrent.EventExecutor;
import io.netty.util.concurrent.EventExecutorChooserFactory;
import io.netty.util.concurrent.ThreadPerTaskExecutor;
import io.netty.util.internal.SystemPropertyUtil;
import net.borisshoes.pulsenet.PulseNet;
import net.borisshoes.pulsenet.feature.Features;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

public class NetworkThreads {
   
   public static final int MOST = 64;
   // Server-list pings and players still logging in are connections too
   private static final int SPARE = 2;
   
   private static volatile int asked;
   private static volatile int playerSlots = 20;
   private static volatile int made;
   private static final Map<EventExecutor, AtomicInteger> connections = new ConcurrentHashMap<>();
   
   public static void setAsked(int threads){
      asked = Math.max(0, threads);
   }
   
   public static void setPlayerSlots(int slots){
      playerSlots = Math.max(1, slots);
   }
   
   static int decide(boolean active, int asked, int vanilla, boolean fixedByAdmin, int playerSlots){
      if(!active) return 0;
      if(asked > 0) return asked;
      if(fixedByAdmin) return 0;
      return Math.max(vanilla, Math.min(MOST, playerSlots + SPARE));
   }
   
   public static @Nullable MultiThreadIoEventLoopGroup create(ThreadFactory threadFactory, IoHandlerFactory ioHandlerFactory){
      int vanilla = Math.max(1, SystemPropertyUtil.getInt("io.netty.eventLoopThreads", NettyRuntime.availableProcessors() * 2));
      boolean fixedByAdmin = SystemPropertyUtil.contains("io.netty.eventLoopThreads");
      int threads = decide(Features.NETWORK_THREAD_PER_PLAYER.isActive(), asked, vanilla, fixedByAdmin, playerSlots);
      if(threads <= 0) return null;
      made = threads;
      PulseNet.log(0, threads + " network threads for " + playerSlots + " player slots, where vanilla would have made " + vanilla);
      return create(threads, threadFactory, ioHandlerFactory);
   }
   
   static MultiThreadIoEventLoopGroup create(int threads, ThreadFactory threadFactory, IoHandlerFactory ioHandlerFactory){
      return new MultiThreadIoEventLoopGroup(threads, new ThreadPerTaskExecutor(threadFactory), LeastBusy::new, ioHandlerFactory);
   }
   
   public static void connected(EventLoop loop){
      connections.computeIfAbsent(loop, k -> new AtomicInteger()).incrementAndGet();
   }
   
   public static void disconnected(EventLoop loop){
      AtomicInteger count = connections.get(loop);
      if(count != null) count.decrementAndGet();
   }
   
   private static int connectionsOn(EventExecutor loop){
      AtomicInteger count = connections.get(loop);
      return count == null ? 0 : count.get();
   }
   
   public static int made(){
      return made;
   }
   
   public static int mostOnOneThread(){
      int most = 0;
      for(AtomicInteger count : connections.values()){
         most = Math.max(most, count.get());
      }
      return most;
   }
   
   public static int threadsInUse(){
      int inUse = 0;
      for(AtomicInteger count : connections.values()){
         if(count.get() > 0) inUse++;
      }
      return inUse;
   }
   
   // Ties go to the next in turn after the last pick: a burst of joins is picked before any of them is counted
   private static class LeastBusy implements EventExecutorChooserFactory.EventExecutorChooser {
      private final EventExecutor[] executors;
      private final AtomicInteger last = new AtomicInteger(-1);
      
      LeastBusy(EventExecutor[] executors){
         this.executors = executors;
      }
      
      @Override
      public EventExecutor next(){
         int start = last.get() + 1;
         int best = -1;
         int fewest = Integer.MAX_VALUE;
         for(int i = 0; i < executors.length; i++){
            int index = Math.floorMod(start + i, executors.length);
            int count = connectionsOn(executors[index]);
            if(count < fewest){
               fewest = count;
               best = index;
            }
         }
         last.set(best);
         return executors[best];
      }
   }
}

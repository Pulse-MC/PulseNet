package net.borisshoes.pulsenet.network;

import io.netty.channel.EventLoop;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.nio.NioIoHandler;
import io.netty.util.concurrent.DefaultThreadFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NetworkThreadsTest {

   private MultiThreadIoEventLoopGroup group;
   private final List<EventLoop> counted = new ArrayList<>();

   @BeforeEach
   void setUp(){
      group = NetworkThreads.create(4, new DefaultThreadFactory("pulsenet-test", true), NioIoHandler.newFactory());
   }

   @AfterEach
   void tearDown(){
      // The counts are kept for the life of the server, so a test hands back what it took
      counted.forEach(NetworkThreads::disconnected);
      group.shutdownGracefully();
   }

   private EventLoop connect(){
      EventLoop loop = group.next();
      NetworkThreads.connected(loop);
      counted.add(loop);
      return loop;
   }

   // ─── How many ───────────────────────────────────────────────────────

   @Test
   void oneForEverySlotAndTwoOver(){
      assertEquals(22, NetworkThreads.decide(true, 0, 4, false, 20));
   }

   @Test
   void neverFewerThanVanilla(){
      assertEquals(48, NetworkThreads.decide(true, 0, 48, false, 20));
   }

   @Test
   void noMoreThanTheMostWithoutBeingAsked(){
      assertEquals(NetworkThreads.MOST, NetworkThreads.decide(true, 0, 4, false, 500));
      assertEquals(200, NetworkThreads.decide(true, 200, 4, false, 500), "a number that was asked for is taken as it is");
   }

   @Test
   void leftToVanillaWhenOffOrWhenTheAdminSetNettysOwnNumber(){
      assertEquals(0, NetworkThreads.decide(false, 16, 4, false, 20));
      assertEquals(0, NetworkThreads.decide(true, 0, 6, true, 20));
      assertEquals(16, NetworkThreads.decide(true, 16, 6, true, 20), "the setting still wins");
   }

   // ─── Which one ──────────────────────────────────────────────────────

   @Test
   void aBurstOfJoinsIsSpreadEvenBeforeAnyIsCounted(){
      Set<EventLoop> picked = new HashSet<>();
      for(int i = 0; i < 4; i++){
         picked.add(group.next());
      }
      assertEquals(4, picked.size());
   }

   @Test
   void aNewConnectionGoesToTheThreadWithTheFewest(){
      EventLoop first = connect();
      EventLoop second = connect();
      EventLoop third = connect();
      EventLoop fourth = connect();
      assertEquals(4, Set.of(first, second, third, fourth).size(), "four connections, four threads");

      // Two leave, and the next two take their places, not whichever thread is next in turn
      NetworkThreads.disconnected(second);
      NetworkThreads.disconnected(fourth);
      counted.remove(second);
      counted.remove(fourth);
      Set<EventLoop> freed = Set.of(second, fourth);
      EventLoop fifth = connect();
      EventLoop sixth = connect();
      assertTrue(freed.contains(fifth) && freed.contains(sixth) && fifth != sixth, "the two free threads were not the ones taken");
   }

   @Test
   void withMoreConnectionsThanThreadsNoneGetsMoreThanItsShare(){
      for(int i = 0; i < 10; i++){
         connect();
      }
      int most = 0;
      int fewest = Integer.MAX_VALUE;
      for(EventLoop loop : Set.copyOf(counted)){
         int count = (int) counted.stream().filter(loop::equals).count();
         most = Math.max(most, count);
         fewest = Math.min(fewest, count);
      }
      assertEquals(3, most);
      assertEquals(2, fewest);
      assertFalse(NetworkThreads.mostOnOneThread() < 3);
   }
}

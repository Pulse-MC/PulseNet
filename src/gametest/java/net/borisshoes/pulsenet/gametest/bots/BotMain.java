package net.borisshoes.pulsenet.gametest.bots;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/**
 * Joins a number of bots to a server from a process of their own and keeps them there until the
 * server closes. For measuring a server that has been given fewer processors than the machine has:
 * inside the game test the bots, the client and the server all share one process and its cores.
 * <p>
 * Arguments: host, port, how many bots, and the most seconds to stay.
 */
public final class BotMain {
   
   private BotMain(){
   }
   
   public static void main(String[] args) throws InterruptedException{
      String host = args.length > 0 ? args[0] : "127.0.0.1";
      int port = args.length > 1 ? Integer.parseInt(args[1]) : 25565;
      int count = args.length > 2 ? Integer.parseInt(args[2]) : 21;
      int seconds = args.length > 3 ? Integer.parseInt(args[3]) : 300;
      
      SharedConstants.tryDetectVersion();
      Bootstrap.bootStrap();
      
      long deadline = System.nanoTime() + seconds * 1_000_000_000L;
      try(BotSwarm swarm = new BotSwarm()){
         // The first to join is the one the server plays its scenario around, so it goes in alone, and with the
         // view of a real player: it is the one whose chunk loading is being measured
         swarm.connect(host, port, 1, 0, 10);
         while(swarm.inPlay() < 1 && swarm.failures().isEmpty() && System.nanoTime() < deadline){
            Thread.sleep(100);
         }
         swarm.connect(host, port, count - 1, 0);
         boolean allJoined = false;
         while(System.nanoTime() < deadline){
            if(!swarm.failures().isEmpty() && !allJoined){
               System.out.println("PULSENET-BOTS failed: " + swarm.failures());
               System.exit(2);
            }
            int inPlay = swarm.inPlay();
            if(!allJoined && inPlay == count){
               allJoined = true;
               System.out.println("PULSENET-BOTS all " + count + " joined");
            }
            if(allJoined && inPlay == 0){
               System.out.println("PULSENET-BOTS the server closed, " + swarm.packetsRead() + " packets read");
               System.exit(0);
            }
            Thread.sleep(250);
         }
         System.out.println("PULSENET-BOTS gave up after " + seconds + " seconds with " + swarm.inPlay() + " of " + count + " in play");
         System.exit(3);
      }
   }
}

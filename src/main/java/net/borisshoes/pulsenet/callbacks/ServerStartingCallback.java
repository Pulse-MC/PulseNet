package net.borisshoes.pulsenet.callbacks;

import net.borisshoes.pulsenet.network.NetworkThreads;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;

public class ServerStartingCallback {
   
   // Runs before the server opens its port, which is when it makes its network threads
   public static void serverStarting(MinecraftServer server){
      if(server instanceof DedicatedServer dedicated){
         NetworkThreads.setPlayerSlots(dedicated.getProperties().maxPlayers.get());
      }
   }
}

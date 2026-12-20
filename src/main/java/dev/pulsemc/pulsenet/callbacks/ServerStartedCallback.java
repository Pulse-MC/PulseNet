package dev.pulsemc.pulsenet.callbacks;

import dev.pulsemc.pulsenet.network.probe.ConnectionProbe;
import net.minecraft.server.MinecraftServer;

public class ServerStartedCallback {
   
   public static void serverStarted(MinecraftServer server){
      ConnectionProbe.compressionThreshold = server.getCompressionThreshold();
   }
}

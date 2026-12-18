package dev.pulsemc.pulsenet.client;

import net.fabricmc.api.ClientModInitializer;

/**
 * The client half of PulseNet. Nothing runs here yet: the client probe and the handshake that
 * tells a server this client has the mod are the next things to be built.
 */
public class PulseNetClient implements ClientModInitializer {

   @Override
   public void onInitializeClient(){
   }
}

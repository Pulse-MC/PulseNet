package net.borisshoes.pulsenet.accessors;

import net.minecraft.network.Connection;

public interface ListenerAccessor {
   
   Connection pulsenet$getConnection();
   
   // Called wherever a flush is about to follow, so that the run is part of it
   void pulsenet$sendParticleRun();
   
   void pulsenet$sampleBacklog(long pendingBytes, long thresholdBytes);
   
   boolean pulsenet$isBackedUp();
   
   boolean pulsenet$beginHold();
   
   boolean pulsenet$flushHeld();
   
   boolean pulsenet$endHold();
}

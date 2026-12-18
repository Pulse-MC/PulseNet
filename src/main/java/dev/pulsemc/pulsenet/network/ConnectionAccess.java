package dev.pulsemc.pulsenet.network;

import dev.pulsemc.pulsenet.network.probe.ConnectionProbe;
import org.jspecify.annotations.Nullable;

/**
 * Added to {@code Connection} by mixin.
 */
public interface ConnectionAccess {

   /** Null when the connection is not probed (client side, or the probe was off when it connected). */
   @Nullable ConnectionProbe pulsenet$getProbe();
}

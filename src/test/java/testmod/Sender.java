package testmod;

import net.borisshoes.pulsenet.network.probe.PacketSources;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;

import java.util.List;
import java.util.Map;

/**
 * Stands in for a mod's class in {@code PacketSourcesTest}: it is outside PulseNet's own package, and
 * it makes the packets it sends, as a sender does.
 */
public final class Sender {
   
   private Sender(){
   }
   
   public static void closeContainer(){
      PacketSources.onSend(new ClientboundContainerClosePacket(1));
   }
   
   public static void closeContainers(int times){
      ClientboundContainerClosePacket packet = new ClientboundContainerClosePacket(1);
      for(int i = 0; i < times; i++){
         PacketSources.onSend(packet);
      }
   }
   
   public static void bundle(){
      PacketSources.onSend(new ClientboundBundlePacket(List.of(new ClientboundContainerClosePacket(1), new ClientboundContainerClosePacket(2), new ClientboundSetTimePacket(1, Map.of()))));
   }
}

package net.borisshoes.pulsenet.network;

import net.borisshoes.pulsenet.feature.Features;
import net.borisshoes.pulsenet.network.probe.ParticleStats;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.server.level.ParticleStatus;
import org.jspecify.annotations.Nullable;

import java.util.concurrent.ThreadLocalRandom;
import java.util.random.RandomGenerator;

public class ParticleGate {
   
   // A quarter of a second, past one busy tick. A burst of chunks sheds a healthy connection's particles too
   public static final int SHED_AFTER_TICKS = 5;
   
   private static volatile long shedThresholdBytes = 256 * 1024L;
   
   public static void setShedThresholdKilobytes(int kilobytes){
      shedThresholdBytes = kilobytes * 1024L;
   }
   
   public static long shedThresholdBytes(){
      return shedThresholdBytes;
   }
   
   public static @Nullable ClientboundLevelParticlesPacket apply(ClientboundLevelParticlesPacket packet, ParticleStatus setting, boolean shedding){
      if(packet.overrideLimiter() || packet.particle().getType().getOverrideLimiter()) return packet;
      if(shedding && Features.SHED_PARTICLES_WHEN_BACKED_UP.isActive()){
         ParticleStats.shedForBacklog();
         return null;
      }
      if(setting != ParticleStatus.ALL && Features.PARTICLE_SETTING_FILTER.isActive()){
         return thin(packet, setting, ThreadLocalRandom.current());
      }
      return packet;
   }
   
   // The client's own draw, made here. Survivors go in a packet the client will not thin again
   static @Nullable ClientboundLevelParticlesPacket thin(ClientboundLevelParticlesPacket packet, ParticleStatus setting, RandomGenerator random){
      // A count of zero is one particle with an exact velocity, and has to stay zero to mean that
      int sent = Math.max(1, packet.count());
      int survivors = 0;
      for(int i = 0; i < sent; i++){
         if(survives(setting, packet.alwaysShow(), random)){
            survivors++;
         }
      }
      if(survivors == 0){
         ParticleStats.droppedForSetting(sent);
         return null;
      }
      ParticleStats.rewrittenForSetting(sent - survivors);
      return new ClientboundLevelParticlesPacket(packet.particle(), true, packet.alwaysShow(), packet.x(), packet.y(), packet.z(),
            packet.xDist(), packet.yDist(), packet.zDist(), packet.xMaxSpeed(), packet.yMaxSpeed(), packet.zMaxSpeed(),
            packet.count() == 0 ? 0 : survivors, packet.randomizationType());
   }
   
   // ClientLevel.calculateParticleLevel, followed by the test doAddParticle makes of its answer
   private static boolean survives(ParticleStatus setting, boolean alwaysShow, RandomGenerator random){
      ParticleStatus level = setting;
      if(alwaysShow && level == ParticleStatus.MINIMAL && random.nextInt(10) == 0){
         level = ParticleStatus.DECREASED;
      }
      if(level == ParticleStatus.DECREASED && random.nextInt(3) == 0){
         level = ParticleStatus.MINIMAL;
      }
      return level != ParticleStatus.MINIMAL;
   }
}

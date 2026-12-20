package net.borisshoes.pulsenet.network.protocol;

import net.borisshoes.pulsenet.PulseNet;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket.RandomizationType;

import java.util.ArrayList;
import java.util.List;

// Written with vanilla's particle codec, so per-player rewrites at encode time (Polymer) still apply
public record ParticleRunPayload(ParticleOptions particle, boolean overrideLimiter, boolean alwaysShow,
                                 float xDist, float yDist, float zDist, float xMaxSpeed, float yMaxSpeed,
                                 float zMaxSpeed,
                                 int count, RandomizationType randomization,
                                 double x, double y, double z, short[] offsets) implements CustomPacketPayload {
   
   public static final Type<ParticleRunPayload> TYPE = new Type<>(PulseNet.pulseId("particle_run"));
   
   // Blocks per step of an offset: a point can come out about a millimetre off
   public static final double STEP = 1.0 / 1024;
   public static final double MAX_OFFSET = Short.MAX_VALUE * STEP;
   public static final int MAX_POINTS = 4096;
   
   public static final StreamCodec<RegistryFriendlyByteBuf, ParticleRunPayload> CODEC = StreamCodec.ofMember(ParticleRunPayload::write, ParticleRunPayload::read);
   
   public static boolean fits(ClientboundLevelParticlesPacket first, ClientboundLevelParticlesPacket next){
      return first.overrideLimiter() == next.overrideLimiter() && first.alwaysShow() == next.alwaysShow()
            && first.count() == next.count() && first.randomizationType() == next.randomizationType()
            && first.xDist() == next.xDist() && first.yDist() == next.yDist() && first.zDist() == next.zDist()
            && first.xMaxSpeed() == next.xMaxSpeed() && first.yMaxSpeed() == next.yMaxSpeed() && first.zMaxSpeed() == next.zMaxSpeed()
            && Math.abs(next.x() - first.x()) <= MAX_OFFSET && Math.abs(next.y() - first.y()) <= MAX_OFFSET && Math.abs(next.z() - first.z()) <= MAX_OFFSET
            && sameParticle(first.particle(), next.particle());
   }
   
   // Most particle options compare by identity, dust included: the two dust kinds are compared by what they hold
   public static boolean sameParticle(ParticleOptions a, ParticleOptions b){
      if(a == b || a.equals(b)) return true;
      if(a.getType() != b.getType()) return false;
      if(a instanceof DustParticleOptions dust && b instanceof DustParticleOptions other){
         return dust.getScale() == other.getScale() && dust.getColor().equals(other.getColor());
      }
      if(a instanceof DustColorTransitionOptions dust && b instanceof DustColorTransitionOptions other){
         return dust.getScale() == other.getScale() && dust.getFromColor().equals(other.getFromColor()) && dust.getToColor().equals(other.getToColor());
      }
      return false;
   }
   
   // The run is at least one packet, each of which fits the first
   public static ParticleRunPayload of(List<ClientboundLevelParticlesPacket> run){
      ClientboundLevelParticlesPacket first = run.getFirst();
      short[] offsets = new short[(run.size() - 1) * 3];
      for(int i = 1; i < run.size(); i++){
         ClientboundLevelParticlesPacket packet = run.get(i);
         offsets[(i - 1) * 3] = (short) Math.round((packet.x() - first.x()) / STEP);
         offsets[(i - 1) * 3 + 1] = (short) Math.round((packet.y() - first.y()) / STEP);
         offsets[(i - 1) * 3 + 2] = (short) Math.round((packet.z() - first.z()) / STEP);
      }
      return new ParticleRunPayload(first.particle(), first.overrideLimiter(), first.alwaysShow(),
            first.xDist(), first.yDist(), first.zDist(), first.xMaxSpeed(), first.yMaxSpeed(), first.zMaxSpeed(),
            first.count(), first.randomizationType(), first.x(), first.y(), first.z(), offsets);
   }
   
   public int points(){
      return offsets.length / 3 + 1;
   }
   
   public List<ClientboundLevelParticlesPacket> unpack(){
      List<ClientboundLevelParticlesPacket> packets = new ArrayList<>(points());
      packets.add(packet(x, y, z));
      for(int i = 0; i < offsets.length; i += 3){
         packets.add(packet(x + offsets[i] * STEP, y + offsets[i + 1] * STEP, z + offsets[i + 2] * STEP));
      }
      return packets;
   }
   
   private ClientboundLevelParticlesPacket packet(double px, double py, double pz){
      return new ClientboundLevelParticlesPacket(particle, overrideLimiter, alwaysShow, px, py, pz, xDist, yDist, zDist, xMaxSpeed, yMaxSpeed, zMaxSpeed, count, randomization);
   }
   
   private void write(RegistryFriendlyByteBuf buf){
      ParticleTypes.STREAM_CODEC.encode(buf, particle);
      buf.writeByte((overrideLimiter ? 1 : 0) | (alwaysShow ? 2 : 0));
      buf.writeFloat(xDist);
      buf.writeFloat(yDist);
      buf.writeFloat(zDist);
      buf.writeFloat(xMaxSpeed);
      buf.writeFloat(yMaxSpeed);
      buf.writeFloat(zMaxSpeed);
      buf.writeVarInt(count);
      RandomizationType.STREAM_CODEC.encode(buf, randomization);
      buf.writeDouble(x);
      buf.writeDouble(y);
      buf.writeDouble(z);
      buf.writeVarInt(offsets.length / 3);
      for(short offset : offsets){
         buf.writeShort(offset);
      }
   }
   
   private static ParticleRunPayload read(RegistryFriendlyByteBuf buf){
      ParticleOptions particle = ParticleTypes.STREAM_CODEC.decode(buf);
      int flags = buf.readByte();
      float xDist = buf.readFloat();
      float yDist = buf.readFloat();
      float zDist = buf.readFloat();
      float xMaxSpeed = buf.readFloat();
      float yMaxSpeed = buf.readFloat();
      float zMaxSpeed = buf.readFloat();
      int count = buf.readVarInt();
      RandomizationType randomization = RandomizationType.STREAM_CODEC.decode(buf);
      double x = buf.readDouble();
      double y = buf.readDouble();
      double z = buf.readDouble();
      int more = buf.readVarInt();
      // Checked before anything that size is set aside for it
      if(more < 0 || more >= MAX_POINTS || buf.readableBytes() < more * 6){
         throw new IllegalArgumentException("a particle run of " + more + " further points in " + buf.readableBytes() + " bytes");
      }
      short[] offsets = new short[more * 3];
      for(int i = 0; i < offsets.length; i++){
         offsets[i] = buf.readShort();
      }
      return new ParticleRunPayload(particle, (flags & 1) != 0, (flags & 2) != 0, xDist, yDist, zDist, xMaxSpeed, yMaxSpeed, zMaxSpeed, count, randomization, x, y, z, offsets);
   }
   
   @Override
   public Type<ParticleRunPayload> type(){
      return TYPE;
   }
}

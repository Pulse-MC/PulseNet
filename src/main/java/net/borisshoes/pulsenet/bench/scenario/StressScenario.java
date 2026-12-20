package net.borisshoes.pulsenet.bench.scenario;

import net.borisshoes.borislib.utils.ParticleEffectUtils;
import net.borisshoes.pulsenet.bench.BenchContext;
import net.borisshoes.pulsenet.bench.Scenario;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class StressScenario implements Scenario {
   
   public enum Mode { BORISLIB, PLAIN, BUNDLED }
   
   private static final int BUNDLE_LIMIT = 4000;
   private static final int[] SPHERE_POINTS = {2000, 1500, 1000};
   private static final double[] SPHERE_RADII = {8, 5, 3};
   private static final ParticleOptions[] SPHERE_DUST = {
         new DustParticleOptions(0xff2200, 1.5f), new DustParticleOptions(0x00ccff, 1.0f), new DustParticleOptions(0xffcc00, 0.8f)};
   private static final int[] RING_COLORS = {0xff00ff, 0x00ff88, 0x8800ff};
   private static final int RINGS = 6;
   private static final int RING_POINTS = 500;
   
   private final String id;
   private final Mode mode;
   
   public StressScenario(String id, Mode mode){
      this.id = id;
      this.mode = mode;
   }
   
   @Override
   public String id(){
      return id;
   }
   
   @Override
   public int defaultAmount(){
      return 200;
   }
   
   @Override
   public @Nullable Component setUp(BenchContext context){
      context.buildPlatform(BenchContext.SITE_A, 4);
      context.placePlayer(BenchContext.SITE_A);
      return null;
   }
   
   @Override
   public void tick(BenchContext context, int tick){
      ServerPlayer player = context.player();
      Vec3 center = player.position().add(0, 1, 0);
      double t = tick * 0.05;
      if(mode == Mode.BORISLIB){
         borisLib(context.level(), center, tick, t);
         return;
      }
      
      List<Packet<? super ClientGamePacketListener>> packets = new ArrayList<>(8000);
      for(int i = 0; i < SPHERE_POINTS.length; i++){
         sphere(packets, center, SPHERE_DUST[i], SPHERE_RADII[i], SPHERE_POINTS[i], t * (i + 1));
      }
      for(int i = 0; i < RINGS; i++){
         double radius = 6 + 2 * Math.sin(t + i);
         circle(packets, center.add(0, -2.5 + i, 0), new DustParticleOptions(RING_COLORS[i % 3], 1.2f), radius, RING_POINTS, t * (1 + i * 0.3));
      }
      
      if(mode == Mode.PLAIN){
         for(Packet<? super ClientGamePacketListener> packet : packets){
            player.connection.send(packet);
         }
      }else{
         for(int from = 0; from < packets.size(); from += BUNDLE_LIMIT){
            player.connection.send(new ClientboundBundlePacket(new ArrayList<>(packets.subList(from, Math.min(packets.size(), from + BUNDLE_LIMIT)))));
         }
      }
   }
   
   private static void borisLib(ServerLevel world, Vec3 center, int tick, double t){
      ParticleEffectUtils.sphere(world, null, center, new DustParticleOptions(0xff2200, 1.5f), 8, 2000, 1, 0, 0, t);
      ParticleEffectUtils.sphere(world, null, center, new DustParticleOptions(0x00ccff, 1.0f), 5, 1500, 1, 0, 0, -t * 1.5);
      ParticleEffectUtils.sphere(world, null, center, new DustParticleOptions(0xffcc00, 0.8f), 3, 1000, 1, 0, 0, t * 3);
      for(int i = 0; i < RINGS; i++){
         double radius = 6 + 2 * Math.sin(t + i);
         Vec3 ringCenter = center.add(0, -2.5 + i, 0);
         ParticleEffectUtils.circle(world, null, ringCenter, new DustParticleOptions(RING_COLORS[i % 3], 1.2f), radius, RING_POINTS, 1, 0, 0, t * (1 + i * 0.3));
      }
      if(tick % 10 == 0){
         for(int i = 0; i < 5; i++){
            double angle = (Math.PI * 2 / 5) * i + t;
            Vec3 end = center.add(Math.cos(angle) * 12, 3 * Math.sin(t + i), Math.sin(angle) * 12);
            ParticleEffectUtils.animatedLightningBolt(world, center, end, 8, 1.5, new DustParticleOptions(0xffffff, 2.0f), 4, 1, 0.05, 0, true, 1, 10);
         }
      }
   }
   
   private static void sphere(List<Packet<? super ClientGamePacketListener>> out, Vec3 center, ParticleOptions dust, double radius, int points, double theta){
      double golden = Math.PI * (3 - Math.sqrt(5));
      for(int i = 0; i < points; i++){
         double y = 1 - 2 * (i + 0.5) / points;
         double ring = Math.sqrt(1 - y * y);
         double angle = golden * i + theta;
         out.add(particle(dust, center.x + radius * ring * Math.cos(angle), center.y + radius * y, center.z + radius * ring * Math.sin(angle)));
      }
   }
   
   private static void circle(List<Packet<? super ClientGamePacketListener>> out, Vec3 center, ParticleOptions dust, double radius, int points, double theta){
      for(int i = 0; i < points; i++){
         double angle = Math.PI * 2 * i / points + theta;
         out.add(particle(dust, center.x + radius * Math.cos(angle), center.y, center.z + radius * Math.sin(angle)));
      }
   }
   
   private static ClientboundLevelParticlesPacket particle(ParticleOptions dust, double x, double y, double z){
      return new ClientboundLevelParticlesPacket(dust, false, false, x, y, z, 0, 0, 0, 0, 1);
   }
}

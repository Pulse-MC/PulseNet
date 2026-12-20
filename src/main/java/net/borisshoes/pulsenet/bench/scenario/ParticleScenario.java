package net.borisshoes.pulsenet.bench.scenario;

import net.borisshoes.borislib.utils.ParticleEffectUtils;
import net.borisshoes.pulsenet.bench.BenchContext;
import net.borisshoes.pulsenet.bench.Scenario;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class ParticleScenario implements Scenario {
   
   private static final ParticleOptions PINK = new DustParticleOptions(0xd300e6, 0.7f);
   private static final ParticleOptions BLUE = new DustParticleOptions(0x12ccff, 0.5f);
   private static final int SPOKES = 8;
   
   public enum When { BEFORE_TICK, IN_TICK, AFTER_TICK }
   
   private final String id;
   private final When when;
   
   public ParticleScenario(String id, When when){
      this.id = id;
      this.when = when;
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
   public void earlyTick(BenchContext context, int tick){
      if(when == When.BEFORE_TICK) draw(context, tick);
   }
   
   @Override
   public void tick(BenchContext context, int tick){
      if(when == When.IN_TICK) draw(context, tick);
   }
   
   @Override
   public void lateTick(BenchContext context, int tick){
      if(when == When.AFTER_TICK) draw(context, tick);
   }
   
   private static void draw(BenchContext context, int tick){
      ServerLevel level = context.level();
      Vec3 center = Vec3.atBottomCenterOf(BenchContext.SITE_A).add(0, 0.2, 7);
      double theta = Math.PI * tick / 30.0;
      
      ParticleEffectUtils.circle(level, null, center, PINK, 4.0, 125, 1, 0, 0, theta);
      ParticleEffectUtils.circle(level, null, center, PINK, 4.4, 125, 1, 0, 0, -theta);
      for(int i = 0; i < SPOKES; i++){
         double angle = theta + Math.PI * 2 * i / SPOKES;
         Vec3 rim = center.add(4.0 * Math.cos(angle), 0, 4.0 * Math.sin(angle));
         ParticleEffectUtils.line(level, null, center, rim, BLUE, 11, 1, 0, 0);
      }
      ParticleEffectUtils.sphere(level, null, center.add(0, 2, 0), ParticleTypes.WITCH, 1.5, 60, 1, 0, 0, theta);
      
      for(int i = 0; i < 10; i++){
         level.sendParticles(ParticleTypes.ENCHANT, center.x, center.y + 1 + i * 0.2, center.z, 5, 0.1, 0.1, 0.1, 0.5);
      }
   }
}

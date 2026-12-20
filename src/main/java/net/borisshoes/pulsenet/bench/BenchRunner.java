package net.borisshoes.pulsenet.bench;

import net.borisshoes.pulsenet.bench.scenario.ChunkScenario;
import net.borisshoes.pulsenet.bench.scenario.EntityScenario;
import net.borisshoes.pulsenet.bench.scenario.HerdScenario;
import net.borisshoes.pulsenet.bench.scenario.HolderScenario;
import net.borisshoes.pulsenet.bench.scenario.IdleScenario;
import net.borisshoes.pulsenet.bench.scenario.InteractScenario;
import net.borisshoes.pulsenet.bench.scenario.ParticleScenario;
import net.borisshoes.pulsenet.bench.scenario.StressScenario;
import net.borisshoes.pulsenet.network.ClientReports;
import net.borisshoes.pulsenet.network.probe.ConnectionProbe;
import net.borisshoes.pulsenet.network.probe.PacketProbe;
import net.borisshoes.pulsenet.network.probe.ProbeSnapshot;
import net.borisshoes.pulsenet.utils.ProbeUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

// Server thread only
public class BenchRunner {
   
   static final int SETTLE_TICKS = 40;
   static final int RESET_TICKS = 5;
   static final int COLLECT_TICKS = 100;
   private static final int PREPARE_TIMEOUT_TICKS = 2400;
   
   private static final Map<String, Scenario> SCENARIOS = new LinkedHashMap<>();
   
   static{
      for(Scenario scenario : List.of(new IdleScenario(), new ParticleScenario("particles", ParticleScenario.When.IN_TICK),
            new ParticleScenario("particlesearly", ParticleScenario.When.BEFORE_TICK), new ParticleScenario("particleslate", ParticleScenario.When.AFTER_TICK),
            new HolderScenario(), new EntityScenario(), new HerdScenario("herd", false), new HerdScenario("pen", true),
            new InteractScenario(), new ChunkScenario("chunks", false), new ChunkScenario("chunkholders", true),
            new StressScenario("particlestress", StressScenario.Mode.BORISLIB), new StressScenario("stressplain", StressScenario.Mode.PLAIN),
            new StressScenario("stressbundled", StressScenario.Mode.BUNDLED))){
         SCENARIOS.put(scenario.id(), scenario);
      }
   }
   
   enum Phase { PREPARE, SETTLE, RESET, RUN, COLLECT }
   
   private static @Nullable Run current;
   
   public static Map<String, Scenario> scenarios(){
      return SCENARIOS;
   }
   
   public static boolean isRunning(){
      return current != null;
   }
   
   public static boolean isMeasuring(){
      Run run = current;
      return run != null && run.phase == Phase.RUN;
   }
   
   public static @Nullable Component start(MinecraftServer server, ServerPlayer player, Scenario scenario, int amount, boolean crowd, Consumer<Component> feedback){
      if(current != null){
         return Component.translatable("command.pulsenet.bench.already_running", current.scenario.id());
      }
      BenchContext context = new BenchContext(server, player, amount);
      Component problem = scenario.setUp(context);
      if(problem != null){
         context.restore();
         return problem;
      }
      if(crowd){
         int gathered = context.gatherCrowd();
         context.note("crowd", gathered);
         feedback.accept(Component.translatable("command.pulsenet.bench.crowd", gathered).withStyle(ChatFormatting.GREEN));
      }
      current = new Run(scenario, context, feedback);
      feedback.accept(Component.translatable("command.pulsenet.bench.started", scenario.id(), amount).withStyle(ChatFormatting.GREEN));
      return null;
   }
   
   public static boolean stop(){
      if(current == null) return false;
      Run run = current;
      finish(run);
      run.feedback.accept(Component.translatable("command.pulsenet.bench.stopped", run.scenario.id()).withStyle(ChatFormatting.YELLOW));
      return true;
   }
   
   public static void tick(MinecraftServer server){
      Run run = current;
      if(run == null) return;
      if(run.context.player().hasDisconnected()){
         stop();
         return;
      }
      run.step();
   }
   
   public static void earlyTick(MinecraftServer server){
      Run run = current;
      if(run == null || run.phase != Phase.RUN || run.scenario.isFinished(run.context, run.phaseTicks)) return;
      run.scenario.earlyTick(run.context, run.phaseTicks);
   }
   
   public static void lateTick(MinecraftServer server){
      Run run = current;
      if(run == null || run.tickedThisTick < 0) return;
      int tick = run.tickedThisTick;
      run.tickedThisTick = -1;
      run.scenario.lateTick(run.context, tick);
   }
   
   private static void finish(Run run){
      run.scenario.tearDown(run.context);
      run.context.restore();
      if(current == run){
         current = null;
      }
   }
   
   private static class Run {
      final Scenario scenario;
      final BenchContext context;
      final Consumer<Component> feedback;
      Phase phase = Phase.PREPARE;
      int phaseTicks;
      int pendingReports;
      int tickedThisTick = -1;
      
      Run(Scenario scenario, BenchContext context, Consumer<Component> feedback){
         this.scenario = scenario;
         this.context = context;
         this.feedback = feedback;
      }
      
      void enter(Phase next){
         phase = next;
         phaseTicks = 0;
      }
      
      void step(){
         switch(phase){
            case PREPARE -> {
               // Both are called every tick: the chunk check counts consecutive quiet ticks
               boolean ready = scenario.isReady(context);
               boolean arrived = context.chunksHaveArrived();
               if(ready && arrived){
                  enter(Phase.SETTLE);
               }else if(++phaseTicks > PREPARE_TIMEOUT_TICKS){
                  finish(this);
                  feedback.accept(Component.translatable("command.pulsenet.bench.never_ready", scenario.id()).withStyle(ChatFormatting.RED));
               }
            }
            case SETTLE -> {
               if(++phaseTicks >= SETTLE_TICKS){
                  PacketProbe.reset();
                  ClientReports.resetAll(context.server());
                  enter(Phase.RESET);
               }
            }
            case RESET -> {
               if(++phaseTicks >= RESET_TICKS){
                  scenario.start(context);
                  enter(Phase.RUN);
               }
            }
            case RUN -> {
               if(scenario.isFinished(context, phaseTicks)){
                  collect();
               }else{
                  scenario.tick(context, phaseTicks);
                  tickedThisTick = phaseTicks;
                  phaseTicks++;
               }
            }
            case COLLECT -> {
               if(pendingReports <= 0 || ++phaseTicks > COLLECT_TICKS){
                  finish(this);
                  feedback.accept(Component.translatable("command.pulsenet.bench.finished", scenario.id()).withStyle(ChatFormatting.GREEN));
               }
            }
         }
      }
      
      private void noteFlushDelays(){
         ConnectionProbe subject = ProbeUtils.probeOf(context.player());
         if(subject == null) return;
         ProbeSnapshot own = PacketProbe.snapshot(subject);
         ProbeSnapshot all = PacketProbe.snapshot();
         context.note("subject_flush_delays", own.flushDelaySamples());
         context.note("subject_flush_delays_5ms_or_more", own.flushDelaysOfAtLeast(5));
         context.note("subject_flush_delays_25ms_or_more", own.flushDelaysOfAtLeast(25));
         context.note("subject_flush_delay_max_ms", String.format(java.util.Locale.ROOT, "%.2f", own.maxFlushDelayMillis()));
         context.note("others_flush_delays", all.flushDelaySamples() - own.flushDelaySamples());
         context.note("others_flush_delays_5ms_or_more", all.flushDelaysOfAtLeast(5) - own.flushDelaysOfAtLeast(5));
         context.note("others_flush_delays_25ms_or_more", all.flushDelaysOfAtLeast(25) - own.flushDelaysOfAtLeast(25));
      }
      
      private void collect(){
         context.note("id", scenario.id());
         context.note("amount", context.amount());
         context.note("measured_ticks", phaseTicks);
         noteFlushDelays();
         pendingReports = Math.max(0, ProbeUtils.write(context.server(), "bench-" + scenario.id(), context.notes(), feedback, feedback, () -> pendingReports--));
         enter(Phase.COLLECT);
      }
   }
}

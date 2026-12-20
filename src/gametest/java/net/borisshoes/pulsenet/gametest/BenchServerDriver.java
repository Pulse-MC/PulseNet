package net.borisshoes.pulsenet.gametest;

import net.borisshoes.borislib.config.ConfigValue;
import net.borisshoes.pulsenet.PulseConfig;
import net.borisshoes.pulsenet.PulseNet;
import net.borisshoes.pulsenet.bench.BenchContext;
import net.borisshoes.pulsenet.bench.BenchRunner;
import net.borisshoes.pulsenet.feature.Preset;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.gamerules.GameRules;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Plays a bench scenario on a dedicated server with nobody at the console: waits for the players,
 * runs the scenario as many times as asked, and stops the server. {@code gradlew runBenchServer}
 * starts such a server, and {@code tools/two-core-bench} gives it two processors and its bots.
 * <p>
 * Does nothing unless {@code -Dpulsenet.bench.server=scenario:amount:players:runs} is set.
 * {@code -Dpulsenet.bench.server.set=name=value,name=value} sets PulseNet settings for the run.
 */
public class BenchServerDriver implements ModInitializer {
   
   private static final Logger LOGGER = LogManager.getLogger("pulsenet-bench-server");
   // A view distance of ten, and a little over
   private static final int GENERATE_RADIUS = 12;
   private static final int SETTLE_TICKS = 200;
   private static final int BETWEEN_RUNS_TICKS = 100;
   // Ten minutes: a server nobody joins must not stay up
   private static final int GIVE_UP_TICKS = 20 * 600;
   
   private String scenario;
   private int amount;
   private int players;
   private int runs;
   
   private int ticks;
   private int settled;
   private int played;
   private boolean running;
   private int pause;
   
   @Override
   public void onInitialize(){
      String spec = System.getProperty("pulsenet.bench.server");
      if(spec == null || spec.isBlank()) return;
      String[] parts = spec.split(":");
      scenario = parts[0];
      amount = Integer.parseInt(parts[1]);
      players = Integer.parseInt(parts[2]);
      runs = Integer.parseInt(parts[3]);
      applySettings(System.getProperty("pulsenet.bench.server.set", ""));
      
      ServerLifecycleEvents.SERVER_STARTED.register(server -> {
         command(server, "whitelist off");
         // What the game test sets too: night, rain and whatever spawns in them would make every run different
         GameRules rules = server.overworld().getGameRules();
         rules.set(GameRules.SPAWN_MOBS, false, server);
         rules.set(GameRules.ADVANCE_TIME, false, server);
         rules.set(GameRules.ADVANCE_WEATHER, false, server);
         // In a new world the two bench sites have never been generated. Doing that inside a run would hold the
         // server for half a minute, which is long enough for every player to time out
         int generated = 0;
         for(BlockPos site : new BlockPos[]{BenchContext.SITE_A, BenchContext.SITE_B}){
            ChunkPos centre = ChunkPos.containing(site);
            for(int x = -GENERATE_RADIUS; x <= GENERATE_RADIUS; x++){
               for(int z = -GENERATE_RADIUS; z <= GENERATE_RADIUS; z++){
                  server.overworld().getChunk(centre.x() + x, centre.z() + z);
                  generated++;
               }
            }
         }
         LOGGER.info("PULSENET-BENCH-SERVER {} chunks at the bench sites are generated", generated);
         LOGGER.info("PULSENET-BENCH-SERVER ready for {} players, {} runs of {} {}", players, runs, scenario, amount);
      });
      ServerTickEvents.END_SERVER_TICK.register(this::tick);
   }
   
   private void tick(MinecraftServer server){
      ticks++;
      if(played >= runs){
         if(--pause <= 0){
            LOGGER.info("PULSENET-BENCH-SERVER done");
            server.halt(false);
         }
         return;
      }
      if(running){
         if(!BenchRunner.isRunning()){
            running = false;
            played++;
            pause = BETWEEN_RUNS_TICKS;
            LOGGER.info("PULSENET-BENCH-SERVER run {} of {} finished", played, runs);
         }
         return;
      }
      if(server.getPlayerList().getPlayerCount() < players){
         settled = 0;
         if(ticks > GIVE_UP_TICKS){
            LOGGER.error("PULSENET-BENCH-SERVER gave up: only {} of {} players joined", server.getPlayerList().getPlayerCount(), players);
            server.halt(false);
         }
         return;
      }
      // Each join is a burst of chunks and of everyone else's player data
      if(++settled < SETTLE_TICKS || --pause > 0) return;
      command(server, "pulse bench " + scenario + " " + amount + " crowd");
      if(!BenchRunner.isRunning()){
         LOGGER.error("PULSENET-BENCH-SERVER the {} scenario did not start", scenario);
         server.halt(false);
         return;
      }
      running = true;
   }
   
   /**
    * {@code name=value,name=value}: set for this run and not saved. {@code preset=maxPerformance} loads a preset.
    */
   @SuppressWarnings({"rawtypes", "unchecked"})
   private static void applySettings(String pairs){
      for(String pair : pairs.split(",")){
         if(pair.isBlank()) continue;
         String name = pair.substring(0, pair.indexOf('=')).trim();
         String text = pair.substring(pair.indexOf('=') + 1).trim();
         if(name.equals("preset")){
            Preset preset = Preset.byId(text);
            if(preset == null) throw new IllegalArgumentException(text + " is not a preset");
            PulseConfig.load(preset, false);
            LOGGER.info("PULSENET-BENCH-SERVER preset {} loaded", text);
            continue;
         }
         boolean found = false;
         for(ConfigValue value : PulseNet.CONFIG.values){
            if(!value.getName().equals(name)) continue;
            Object parsed = value.getFromString(text);
            if(parsed == null) throw new IllegalArgumentException(text + " is not a value for " + name);
            value.setValue(parsed);
            found = true;
            LOGGER.info("PULSENET-BENCH-SERVER {} set to {}", name, text);
         }
         if(!found) throw new IllegalArgumentException(name + " is not a PulseNet setting");
      }
   }
   
   private static void command(MinecraftServer server, String command){
      server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
   }
}

package net.borisshoes.pulsenet.gametest;

import net.borisshoes.pulsenet.PulseNet;
import net.borisshoes.pulsenet.bench.BenchRunner;
import net.borisshoes.pulsenet.PulseConfig;
import net.borisshoes.pulsenet.bench.BenchContext;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.borisshoes.pulsenet.feature.Feature;
import net.borisshoes.pulsenet.feature.Preset;
import net.borisshoes.pulsenet.network.probe.PacketSources;
import net.borisshoes.pulsenet.gametest.bots.BotSwarm;
import net.borisshoes.borislib.config.ConfigValue;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldBuilder;
import net.minecraft.client.InactivityFpsLimit;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.world.level.gamerules.GameRules;

import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.stream.Stream;

/**
 * Plays every bench scenario several times against a dedicated server, with a real client, and
 * lays the runs side by side so it is plain which numbers repeat and which do not.
 * <p>
 * Run with {@code gradlew runClientGameTest -Pbench}. It takes several minutes and writes the CSVs
 * and {@code summary.md} to {@code build/bench}. Server and client share one JVM here, so read
 * packet counts, bytes and chunk rates from it, not CPU time.
 */
public class BenchScenariosTest implements FabricClientGameTest {

   static final String ENABLED = "pulsenet.bench";
   private static final String OUTPUT = "pulsenet.bench.out";

   // -Pbench=particles,holders plays only those, and -PbenchRuns=1 plays each once, for trying a change quickly
   private static final int RUNS = Integer.getInteger("pulsenet.bench.runs", 3);
   private static final String[] SCENARIOS = System.getProperty("pulsenet.bench.scenarios", "").isBlank()
         ? new String[]{"idle", "particles", "particlesearly", "particleslate", "holders", "entities", "herd", "pen", "interact", "chunks", "chunkholders"}
         : System.getProperty("pulsenet.bench.scenarios").split(",");
   // -PbenchProfile also samples where the server thread and its network threads spend their time
   private static final boolean PROFILE = Boolean.getBoolean("pulsenet.bench.profile");
   // -PbenchBots=50 joins that many fake players before the first run and plays every scenario with them gathered
   // around the real client. -PbenchSwing makes each of them swing its arm twenty times a second throughout
   private static final int BOTS = Integer.getInteger("pulsenet.bench.bots", 0);
   private static final boolean SWING = Boolean.getBoolean("pulsenet.bench.swing");
   // -PbenchSlowBots=2 puts that many of the bots on a link of about 80 KB a second while a scenario runs
   private static final int SLOW_BOTS = Integer.getInteger("pulsenet.bench.slowbots", 0);
   // -PbenchParticles=decreased (or minimal) is the real client's particle setting
   private static final String PARTICLES = System.getProperty("pulsenet.bench.particles", "all");
   // -PbenchSingleplayer plays in a singleplayer world, where server and client talk over an in-memory connection
   // with no encoding, instead of joining a dedicated server over a socket. No bots there
   private static final boolean SINGLEPLAYER = Boolean.getBoolean("pulsenet.bench.singleplayer");
   // -PbenchUncapped lifts the client's frame rate limits, so that frames per second says what a frame costs
   private static final boolean UNCAPPED = Boolean.getBoolean("pulsenet.bench.uncapped");
   // -PbenchAmount=400 runs each scenario for that long instead of its own length
   private static final int AMOUNT = Integer.getInteger("pulsenet.bench.amount", 0);
   // -PbenchAlternate=featureA,featureB switches those features off for runs 1, 3, 5 and back on for runs 2, 4, 6,
   // so the two are compared inside one session, with whatever drifts over a session falling on both alike
   private static final List<String> ALTERNATE = Arrays.stream(System.getProperty("pulsenet.bench.alternate", "").split(","))
         .map(String::trim).filter(id -> !id.isEmpty()).toList();
   // -PbenchPreset=minimalImpact (or allDisabled) loads that preset before the first run. Left out, the features are a
   // new install's, which is maxPerformance
   private static final String PRESET = System.getProperty("pulsenet.bench.preset");
   // -PbenchOff=featureA,featureB keeps those features off for the whole session
   private static final List<String> OFF = Arrays.stream(System.getProperty("pulsenet.bench.off", "").split(","))
         .map(String::trim).filter(id -> !id.isEmpty()).toList();
   // -PbenchSources switches the probe's source tracking on, lists each scenario's senders, and checks the scenarios
   // whose sender is known. With a number, that many call stacks are read a second
   private static final String SOURCES = System.getProperty("pulsenet.bench.sources");
   /** Which chain of senders must account for nearly all of a scenario's packets of one kind, or of every kind if none is named. */
   private record ExpectedSource(@Nullable String packetType, String chain) {
   }
   private static final Map<String, ExpectedSource> EXPECTED_SOURCES = Map.of(
         "particles", new ExpectedSource("ClientboundLevelParticlesPacket", "pulsenet > borislib > minecraft:ServerLevel"),
         "particleslate", new ExpectedSource("ClientboundLevelParticlesPacket", "pulsenet > borislib > minecraft:ServerLevel"),
         "stressplain", new ExpectedSource("ClientboundLevelParticlesPacket", "pulsenet"),
         "particlestress", new ExpectedSource("ClientboundLevelParticlesPacket", "pulsenet > borislib > minecraft:ServerLevel"),
         "holders", new ExpectedSource("ClientboundSetEntityDataPacket", "polymer-virtual-entity"),
         "entities", new ExpectedSource(null, "minecraft:ServerEntity"));
   // In these, where the client has each mob is compared with where the server has it, all through the run
   private static final List<String> POSITION_CHECKED = List.of("herd", "pen");
   // Twenty ticks a second, and the chunk scenarios have to load two views before they start
   private static final int RUN_TIMEOUT_TICKS = 20 * 240;

   /** The rows worth comparing between runs: where to find each one and what to call it. */
   private record Metric(String name, boolean client, String key) {
   }

   private static final List<Metric> METRICS = List.of(
         new Metric("measured ticks", false, "scenario,measured_ticks"),
         new Metric("packets", false, "sum:packet_count"),
         new Metric("bytes before compression", false, "sum:packet_bytes"),
         new Metric("bytes on the wire", false, "wire,bytes"),
         new Metric("flushes with data", false, "wire,data_flushes"),
         new Metric("event loop tasks", false, "wire,off_loop_tasks"),
         new Metric("sends flushed alone", false, "sends,flushed_alone_on_server_thread"),
         new Metric("average ms a packet waits for a flush", false, "wait,average_millis"),
         new Metric("server thread: ms of work a tick", false, "tick,average_millis"),
         new Metric("server thread: longest tick ms", false, "tick,max_millis"),
         new Metric("server thread: ms a tick handling client packets", false, "tick,packet_phase_average_millis"),
         new Metric("packet phase: flushes when the hold ended", false, "hold,holdPacketPhaseFlushes_flushes"),
         new Metric("packet phase: average ms held", false, "hold,holdPacketPhaseFlushes_average_millis"),
         new Metric("packet phase: longest ms held", false, "hold,holdPacketPhaseFlushes_max_millis"),
         new Metric("before tick: flushes when the hold ended", false, "hold,holdBeforeTickFlushes_flushes"),
         new Metric("before tick: average ms held", false, "hold,holdBeforeTickFlushes_average_millis"),
         new Metric("before tick: longest ms held", false, "hold,holdBeforeTickFlushes_max_millis"),
         new Metric("after tick: flushes when the hold ended", false, "hold,holdAfterTickFlushes_flushes"),
         new Metric("after tick: average ms held", false, "hold,holdAfterTickFlushes_average_millis"),
         new Metric("after tick: longest ms held", false, "hold,holdAfterTickFlushes_max_millis"),
         new Metric("particle gate: packets dropped for the setting", false, "particle_gate,dropped_for_setting"),
         new Metric("particle gate: packets thinned for the setting", false, "particle_gate,rewritten_for_setting"),
         new Metric("particle gate: packets shed for a backlog", false, "particle_gate,shed_for_backlog"),
         new Metric("most bytes waiting on a connection", false, "backlog,max_bytes"),
         new Metric("slow bots still connected", false, "bots,slow_still_connected"),
         new Metric("flushes the network thread was slow to reach (5 ms+): subject", false, "scenario,subject_flush_delays_5ms_or_more"),
         new Metric("the same, 25 ms or more: subject", false, "scenario,subject_flush_delays_25ms_or_more"),
         new Metric("flushes asked for: everybody else", false, "scenario,others_flush_delays"),
         new Metric("slow to reach (5 ms+): everybody else", false, "scenario,others_flush_delays_5ms_or_more"),
         new Metric("the same, 25 ms or more: everybody else", false, "scenario,others_flush_delays_25ms_or_more"),
         new Metric("velocity packets", false, "packet_count,ClientboundSetEntityMotionPacket"),
         new Metric("move packets", false, "packet_count,Pos"),
         new Metric("move and turn packets", false, "packet_count,PosRot"),
         new Metric("turn packets", false, "packet_count,Rot"),
         new Metric("head turn packets", false, "packet_count,ClientboundRotateHeadPacket"),
         new Metric("mob velocity: sends vanilla wanted, thinned kinds", false, "mob_velocity,wanted"),
         new Metric("mob velocity: of those, held back", false, "mob_velocity,held_back"),
         new Metric("mob velocity: of those, forced", false, "mob_velocity,forced"),
         new Metric("mob pushes kept at the mob's own pace", false, "mob_pushes,kept_at_own_pace"),
         new Metric("small packets", false, "small_packets,count"),
         new Metric("particle packets", false, "particles,packets"),
         new Metric("particles in runs", false, "particles,packets_in_runs"),
         new Metric("bundles", false, "bundles,sent"),
         new Metric("bundles after a bundle", false, "bundles,directly_after_a_bundle"),
         new Metric("entity updates", false, "entity_updates,total"),
         new Metric("chunks sent", false, "chunks,encoded"),
         new Metric("other packets inside chunk batches", false, "chunk_batch_window,other_packets"),
         new Metric("other bytes inside chunk batches", false, "chunk_batch_window,other_bytes"),
         new Metric("ticks per teleport", false, "average:scenario,teleport_"),
         new Metric("client: packets decoded", true, "network_thread,packets_decoded"),
         new Metric("client: bytes received", true, "network_thread,bytes"),
         new Metric("client: most particles alive", true, "particles,max_alive"),
         new Metric("client: ms per chunk", true, "chunks,average_millis_per_chunk"),
         new Metric("client: lowest chunks/tick asked for", true, "chunks,min_desired_per_tick"),
         new Metric("client: packets per frame", true, "packet_handling,average_packets_per_frame"),
         new Metric("client: ms handling packets per frame", true, "packet_handling,average_millis_per_frame"),
         new Metric("client: mob positions compared with the server", true, "mob_positions,samples"),
         new Metric("client: average blocks a mob is from where the server has it", true, "mob_positions,average_blocks_off"),
         new Metric("client: most blocks a mob was off", true, "mob_positions,most_blocks_off"),
         new Metric("client: mobs the client did not have", true, "mob_positions,not_on_client"),
         new Metric("client: frames per second", true, "frames,per_second"),
         new Metric("client: longest frame ms", true, "frames,max_millis"),
         new Metric("client: most ms handling packets in one frame", true, "packet_handling,max_millis_in_a_frame")
   );

   @Override
   public void runTest(ClientGameTestContext context){
      if(!Boolean.getBoolean(ENABLED)) return;

      Path probeFolder = FabricLoader.getInstance().getGameDir().resolve("pulsenet-probe");
      Path output = Path.of(System.getProperty(OUTPUT, "bench-results"));
      Map<String, List<Map<String, String>[]>> results = new LinkedHashMap<>();
      Map<String, List<CpuProfile.Result>> profiles = new LinkedHashMap<>();
      try{
         Files.createDirectories(output);
         for(Path old : list(output)){
            Files.delete(old);
         }
      }catch(IOException e){
         throw new AssertionError("could not clear " + output, e);
      }

      Properties properties = new Properties();
      properties.setProperty("view-distance", "10");
      // The harness allows one player unless told otherwise
      properties.setProperty("max-players", String.valueOf(BOTS + 10));
      // The server sends no more than the client asks for, and the test client asks for very little
      context.runOnClient(client -> client.options.renderDistance().set(10));
      context.runOnClient(client -> client.options.particles().set(ParticleStatus.valueOf(PARTICLES.toUpperCase(Locale.ROOT))));
      // Real terrain from a fixed seed, so chunk sizes are realistic and the same every time
      if(UNCAPPED){
         context.runOnClient(client -> {
            client.options.enableVsync().set(false);
            client.options.framerateLimit().set(260);
            // Left alone, the client drops to 30 frames a second a minute after the last key press
            client.options.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
         });
      }
      check(!SINGLEPLAYER || BOTS == 0, "bots cannot join a singleplayer world");
      TestWorldBuilder builder = context.worldBuilder().setUseConsistentSettings(false)
            .adjustSettings(settings -> {
               settings.setSeed("pulsenet");
               // Night, rain and whatever spawns in them would make every run different
               settings.getGameRules().set(GameRules.SPAWN_MOBS, false, null);
               settings.getGameRules().set(GameRules.ADVANCE_TIME, false, null);
               settings.getGameRules().set(GameRules.ADVANCE_WEATHER, false, null);
            });
      try(World world = World.open(builder, properties);
          BotSwarm swarm = new BotSwarm()){
         TestServerContext server = world.server();
         // The harness's own chunk waits expect the corners of the square, which the server never sends for a
         // view wider than 5. Each run waits for its chunks itself, so joining only needs a moment
         context.waitTicks(100);
         context.runOnClient(client -> client.getConnection().sendCommand("pulseclient bench allow"));
         context.waitTicks(10);

         if(BOTS > 0){
            // The harness whitelists the test client and nobody else
            server.runCommand("whitelist off");
            swarm.connect("127.0.0.1", 25565, BOTS, SLOW_BOTS);
            int waited = 0;
            while(swarm.inPlay() < BOTS){
               check(swarm.failures().isEmpty(), "a bot could not join: " + swarm.failures());
               context.waitTicks(10);
               waited += 10;
               check(waited < 20 * 120, "only " + swarm.inPlay() + " of " + BOTS + " bots had joined after two minutes");
            }
            // Let the joins settle: each one is a burst of chunks and of everyone else's player data
            context.waitTicks(100);
            int online = server.computeOnServer(minecraftServer -> minecraftServer.getPlayerList().getPlayerCount());
            check(online == BOTS + 1, "the server has " + online + " players online, not the client and " + BOTS + " bots");
            swarm.setSwinging(SWING);
         }

         if(PRESET != null){
            Preset preset = Preset.byId(PRESET);
            check(preset != null, PRESET + " is not a preset");
            // Not saved: the next session starts as a new install again
            server.runOnServer(minecraftServer -> PulseConfig.load(preset, false));
         }
         if(!OFF.isEmpty()){
            server.runOnServer(minecraftServer -> setFeatures(OFF, Feature.Mode.OFF));
         }
         if(SOURCES != null){
            server.runOnServer(minecraftServer -> {
               if(SOURCES.matches("\\d+")) PacketSources.setSamplesPerSecond(Integer.parseInt(SOURCES));
               PacketSources.setEnabled(true);
            });
         }

         for(String scenario : SCENARIOS){
            List<Map<String, String>[]> runs = new ArrayList<>();
            for(int run = 0; run < RUNS; run++){
               if(!ALTERNATE.isEmpty()){
                  Feature.Mode mode = run % 2 == 0 ? Feature.Mode.OFF : Feature.Mode.AUTO;
                  server.runOnServer(minecraftServer -> setFeatures(ALTERNATE, mode));
               }
               List<Path> before = list(probeFolder);
               server.runCommand("pulse bench " + scenario + (AMOUNT > 0 ? " " + AMOUNT : "") + (BOTS > 0 ? " crowd" : ""));
               boolean started = server.computeOnServer(minecraftServer -> BenchRunner.isRunning());
               check(started, "the " + scenario + " scenario did not start");

               int waited = 0;
               PositionCheck positions = POSITION_CHECKED.contains(scenario) ? new PositionCheck() : null;
               boolean throttled = false;
               CpuProfile.Session recording = null;
               boolean profiled = false;
               while(server.computeOnServer(minecraftServer -> BenchRunner.isRunning())){
                  if(SLOW_BOTS > 0){
                     // Only while measuring: a slow link during the set-up would hold the whole run back
                     boolean measuring = server.computeOnServer(minecraftServer -> BenchRunner.isMeasuring());
                     if(measuring != throttled){
                        throttled = measuring;
                        swarm.setThrottled(throttled);
                     }
                  }
                  if(PROFILE && !profiled){
                     // Only the measured window is sampled, to the nearest tick
                     boolean measuring = server.computeOnServer(minecraftServer -> BenchRunner.isMeasuring());
                     if(measuring && recording == null){
                        recording = CpuProfile.start();
                     }else if(!measuring && recording != null){
                        profiles.computeIfAbsent(scenario, k -> new ArrayList<>())
                              .add(recording.finish(output.resolve("profile-" + scenario + "-" + (run + 1) + ".jfr")));
                        profiled = true;
                     }
                  }
                  if(positions != null && server.computeOnServer(minecraftServer -> BenchRunner.isMeasuring())){
                     positions.sample(context, server);
                  }
                  int step = (PROFILE && !profiled) || SLOW_BOTS > 0 ? 1 : positions != null ? 5 : 10;
                  context.waitTicks(step);
                  waited += step;
                  check(waited < RUN_TIMEOUT_TICKS, "the " + scenario + " scenario did not finish");
               }
               context.waitTicks(10);

               List<Path> written = list(probeFolder);
               written.removeAll(before);
               Path serverCsv = only(written, scenario, false);
               Path clientCsv = only(written, scenario, true);
               @SuppressWarnings("unchecked")
               Map<String, String>[] pair = new Map[]{readCsv(serverCsv), readCsv(clientCsv)};
               if(positions != null){
                  positions.addTo(pair[1]);
               }
               if(SLOW_BOTS > 0){
                  swarm.setThrottled(false);
                  pair[0].put("bots,slow_still_connected", String.valueOf(swarm.slowInPlay()));
                  // Let what they fell behind by drain before the next run starts
                  context.waitTicks(200);
               }
               runs.add(pair);
            }
            results.put(scenario, runs);
         }
         check(swarm.failures().isEmpty(), "a bot dropped out during the runs: " + swarm.failures());
      }

      String summary = summarise(results) + sourceSummary(results) + cpuSummary(profiles);
      System.out.println("PULSENET-BENCH summary\n" + summary);
      try{
         Files.writeString(output.resolve("summary.md"), summary);
         for(Path file : list(probeFolder)){
            Files.copy(file, output.resolve(file.getFileName()), StandardCopyOption.REPLACE_EXISTING);
         }
      }catch(IOException e){
         throw new AssertionError("could not write the bench results to " + output, e);
      }

      // What a scenario sends on purpose must repeat. What the world adds around it need not
      if(RUNS > 1 && ALTERNATE.isEmpty()){
         checkRepeats(results, "particles", "particle packets", 0);
         checkRepeats(results, "particleslate", "particle packets", 0);
         checkRepeats(results, "particlesearly", "particle packets", 0);
         checkRepeats(results, "particles", "bytes on the wire", 0.02);
         checkRepeats(results, "holders", "entity updates", 0.02);
         // With the mob features on, how many of the herd's velocities go out depends on when each mob was last sent one
         if(PRESET != null && !PRESET.equalsIgnoreCase(Preset.MAX_PERFORMANCE.id())) checkRepeats(results, "entities", "entity updates", 0.02);
         checkRepeats(results, "chunks", "chunks sent", 0);
         checkRepeats(results, "chunkholders", "other packets inside chunk batches", 0.02);
      }
   }

   // ─── Positions ──────────────────────────────────────────────────────

   /**
    * How far the client's mobs are from where the server has them. The client is always a little
    * behind, by its interpolation and by however the two threads happen to fall, so the figure is not
    * nothing in vanilla either. It is there to be compared between runs with a feature off and on.
    */
   private static final class PositionCheck {
      private double total;
      private double worst;
      private long samples;
      private long missing;

      void sample(ClientGameTestContext context, TestServerContext server){
         Map<Integer, Vec3> onServer = server.computeOnServer(minecraftServer -> {
            Map<Integer, Vec3> found = new HashMap<>();
            Vec3 site = Vec3.atCenterOf(BenchContext.SITE_A);
            for(Entity entity : minecraftServer.overworld().getAllEntities()){
               if(entity instanceof Mob && entity.position().distanceToSqr(site) < 30 * 30){
                  found.put(entity.getId(), entity.position());
               }
            }
            return found;
         });
         Map<Integer, Vec3> onClient = context.computeOnClient(client -> {
            Map<Integer, Vec3> found = new HashMap<>();
            if(client.level == null) return found;
            for(Integer id : onServer.keySet()){
               Entity entity = client.level.getEntity(id);
               if(entity != null) found.put(id, entity.position());
            }
            return found;
         });
         onServer.forEach((id, position) -> {
            Vec3 seen = onClient.get(id);
            if(seen == null){
               missing++;
               return;
            }
            double distance = seen.distanceTo(position);
            total += distance;
            worst = Math.max(worst, distance);
            samples++;
         });
      }

      void addTo(Map<String, String> clientCsv){
         clientCsv.put("mob_positions,samples", String.valueOf(samples));
         clientCsv.put("mob_positions,not_on_client", String.valueOf(missing));
         clientCsv.put("mob_positions,average_blocks_off", String.format(Locale.ROOT, "%.4f", samples > 0 ? total / samples : 0));
         clientCsv.put("mob_positions,most_blocks_off", String.format(Locale.ROOT, "%.4f", worst));
      }
   }

   // ─── Sources ────────────────────────────────────────────────────────

   /** Each scenario's senders in its first run, and a check of the ones that are known in advance. */
   private static String sourceSummary(Map<String, List<Map<String, String>[]>> results){
      if(SOURCES == null) return "";
      StringBuilder out = new StringBuilder();
      out.append("\n## Where the packets came from\n\n");
      out.append("First run of each scenario. Packets are counted when a mod or vanilla asks for them to be sent; bytes are an estimate ");
      out.append("from each packet type's average size, before compression.\n");
      for(Map.Entry<String, List<Map<String, String>[]>> scenario : results.entrySet()){
         Map<String, String> csv = scenario.getValue().getFirst()[0];
         double seen = number(csv, "sources,sends_seen");
         double realBytes = lookUp(csv, "sum:packet_bytes");
         double estimated = 0;
         out.append("\n### ").append(scenario.getKey()).append("\n\n");
         out.append(format(seen)).append(" sends, ").append(format(number(csv, "sources,stacks_read"))).append(" call stacks read.\n\n");
         out.append("| Source | Packets | Share | Estimated KB |\n|---|---:|---:|---:|\n");
         List<String> chains = new ArrayList<>();
         for(String key : csv.keySet()){
            if(key.startsWith("source_packets,")) chains.add(key.substring("source_packets,".length()));
         }
         chains.sort(Comparator.comparingDouble((String chain) -> number(csv, "source_packets," + chain)).reversed());
         for(String chain : chains){
            double packets = number(csv, "source_packets," + chain);
            double bytes = number(csv, "source_estimated_bytes," + chain);
            estimated += bytes;
            out.append("| ").append(chain).append(" | ").append(format(packets)).append(" | ")
                  .append(String.format(Locale.ROOT, "%.1f%%", seen > 0 ? packets / seen * 100 : 0)).append(" | ").append(format(bytes / 1024)).append(" |\n");
         }
         out.append("\nEstimated ").append(format(estimated / 1024)).append(" KB against ").append(format(realBytes / 1024)).append(" KB encoded.\n");

         ExpectedSource expected = EXPECTED_SOURCES.get(scenario.getKey());
         // A crowd adds senders of its own (every bot's arm swings), so "all of this scenario's packets" only holds without one
         if(expected != null && (expected.packetType() != null || BOTS == 0)){
            double ofType = 0;
            double fromExpected = 0;
            String what = expected.packetType() == null ? "packets" : expected.packetType();
            if(expected.packetType() == null){
               ofType = seen;
               fromExpected = number(csv, "source_packets," + expected.chain());
            }else{
               for(Map.Entry<String, String> row : csv.entrySet()){
                  if(!row.getKey().startsWith("source_type_packets,") || !row.getKey().endsWith(" | " + expected.packetType())) continue;
                  double packets = Double.parseDouble(row.getValue());
                  ofType += packets;
                  if(row.getKey().equals("source_type_packets," + expected.chain() + " | " + expected.packetType())) fromExpected += packets;
               }
            }
            out.append(String.format(Locale.ROOT, "%.1f%%", ofType > 0 ? fromExpected / ofType * 100 : 0)).append(" of its ").append(what)
                  .append(" were filed under `").append(expected.chain()).append("`.\n");
            check(ofType > 0 && fromExpected >= ofType * 0.95, "in " + scenario.getKey() + " only " + format(fromExpected) + " of " + format(ofType) + " "
                  + what + " were filed under " + expected.chain() + ":\n" + out);
         }
      }
      return out.toString();
   }

   private static double number(Map<String, String> csv, String key){
      String value = csv.get(key);
      return value == null ? 0 : Double.parseDouble(value);
   }

   // ─── Summary ────────────────────────────────────────────────────────

   private static String summarise(Map<String, List<Map<String, String>[]>> results){
      StringBuilder out = new StringBuilder();
      out.append("# PulseNet bench: ").append(RUNS).append(" runs of each scenario\n\n");
      if(!ALTERNATE.isEmpty()) out.append("Runs marked off and on switch ").append(String.join(" and ", ALTERNATE)).append(". ");
      out.append("Preset: ").append(PRESET != null ? PRESET : "maxPerformance, as a new install").append(". ");
      if(!OFF.isEmpty()) out.append("Off throughout: ").append(String.join(", ", OFF)).append(". ");
      out.append("\n\n");
      if(BOTS > 0){
         out.append("With ").append(BOTS).append(" bots gathered around the client").append(SWING ? ", each swinging its arm every tick" : "").append(". ");
         out.append("Server figures are totals over every connection; client figures are the one real client's.\n\n");
      }
      out.append("Spread is the gap between the highest and lowest run, as a share of their average.\n");
      for(Map.Entry<String, List<Map<String, String>[]>> scenario : results.entrySet()){
         out.append("\n## ").append(scenario.getKey()).append("\n\n| Measure |");
         for(int run = 0; run < RUNS; run++) out.append(" Run ").append(runLabel(run)).append(" |");
         out.append(" Spread |\n|---|");
         out.append("---:|".repeat(RUNS + 1)).append("\n");
         for(Metric metric : METRICS){
            double[] values = values(scenario.getValue(), metric);
            if(values == null) continue;
            out.append("| ").append(metric.name()).append(" |");
            for(double value : values) out.append(" ").append(format(value)).append(" |");
            out.append(" ").append(String.format(Locale.ROOT, "%.1f%%", spread(values) * 100)).append(" |\n");
         }
      }
      return out.toString();
   }

   /** The world a session is played in, either kind, as something to run commands on and to close. */
   private record World(TestServerContext server, Runnable closer) implements AutoCloseable {
      static World open(TestWorldBuilder builder, Properties properties){
         if(SINGLEPLAYER){
            TestSingleplayerContext singleplayer = builder.create();
            return new World(singleplayer.getServer(), singleplayer::close);
         }
         ServerStart.checkEula();
         TestDedicatedServerContext dedicated = builder.createServer(properties);
         TestDedicatedServerConnection connection = dedicated.connect();
         return new World(dedicated, () -> {
            connection.close();
            dedicated.close();
         });
      }

      @Override
      public void close(){
         closer.run();
      }
   }

   private static String cpuSummary(Map<String, List<CpuProfile.Result>> profiles){
      if(profiles.isEmpty()) return "";
      StringBuilder out = new StringBuilder();
      out.append("\n## Where the time went\n\n");
      out.append("Milliseconds of work during the measured window, from stack samples. Time a thread spent with nothing to do is left out. ");
      out.append("Server and client share this JVM, and their network threads share a name, so those are split by direction: ");
      out.append("sending is the server's side and receiving the client's.\n");
      out.append("\n### Server thread\n\n| Scenario | Run | Busy ms |");
      CpuProfile.SERVER_CATEGORIES.forEach(category -> out.append(" ").append(category).append(" |"));
      out.append("\n|---|---:|---:|").append("---:|".repeat(CpuProfile.SERVER_CATEGORIES.size())).append("\n");
      profiles.forEach((scenario, runs) -> {
         for(int i = 0; i < runs.size(); i++){
            out.append("| ").append(scenario).append(" | ").append(runLabel(i)).append(" | ").append(millis(runs.get(i).serverMillis())).append(" |");
            runs.get(i).serverThread().values().forEach(value -> out.append(" ").append(millis(value)).append(" |"));
            out.append("\n");
         }
      });
      out.append("\n### Network threads\n\n| Scenario | Run | Sending ms |");
      CpuProfile.SENDING_CATEGORIES.forEach(category -> out.append(" ").append(category).append(" |"));
      out.append(" Receiving ms | Sample every (ms): Java, native |\n|---|---:|---:|").append("---:|".repeat(CpuProfile.SENDING_CATEGORIES.size())).append("---:|---:|\n");
      profiles.forEach((scenario, runs) -> {
         for(int i = 0; i < runs.size(); i++){
            CpuProfile.Result result = runs.get(i);
            out.append("| ").append(scenario).append(" | ").append(runLabel(i)).append(" | ").append(millis(result.sendingMillis())).append(" |");
            result.sending().values().forEach(value -> out.append(" ").append(millis(value)).append(" |"));
            out.append(" ").append(millis(result.receivingMillis())).append(" | ")
                  .append(String.format(Locale.ROOT, "%.2f, %.2f", result.javaPeriodMillis(), result.nativePeriodMillis())).append(" |\n");
         }
      });
      return out.toString();
   }

   private static String runLabel(int run){
      if(ALTERNATE.isEmpty()) return String.valueOf(run + 1);
      return (run + 1) + (run % 2 == 0 ? " (off)" : " (on)");
   }

   @SuppressWarnings({"unchecked", "rawtypes"})
   private static void setFeatures(List<String> ids, Feature.Mode mode){
      for(String id : ids){
         boolean found = false;
         for(ConfigValue value : PulseNet.CONFIG.values){
            if(value.getName().equals(id)){
               value.setValue(mode);
               found = true;
            }
         }
         check(found, id + " is not a setting");
      }
   }

   private static String millis(double value){
      return String.format(Locale.ROOT, "%.0f", value);
   }

   /** One value per run, or null if no run has the row or every run has zero. */
   private static double[] values(List<Map<String, String>[]> runs, Metric metric){
      double[] values = new double[runs.size()];
      boolean any = false;
      for(int i = 0; i < runs.size(); i++){
         Map<String, String> csv = runs.get(i)[metric.client() ? 1 : 0];
         Double value = lookUp(csv, metric.key());
         if(value == null) return null;
         values[i] = value;
         any |= value != 0;
      }
      return any ? values : null;
   }

   private static Double lookUp(Map<String, String> csv, String key){
      if(key.startsWith("sum:") || key.startsWith("average:")){
         String prefix = key.substring(key.indexOf(':') + 1);
         double total = 0;
         int count = 0;
         for(Map.Entry<String, String> row : csv.entrySet()){
            if(!row.getKey().startsWith(prefix)) continue;
            try{
               total += Double.parseDouble(row.getValue());
               count++;
            }catch(NumberFormatException ignored){
               // Rows such as the site a teleport went to are words, not numbers
            }
         }
         if(count == 0) return key.startsWith("sum:") ? 0.0 : null;
         return key.startsWith("sum:") ? total : total / count;
      }
      String value = csv.get(key);
      if(value == null) return null;
      double number = Double.parseDouble(value);
      return Double.isNaN(number) ? null : number;
   }

   private static double spread(double[] values){
      double min = Double.MAX_VALUE;
      double max = -Double.MAX_VALUE;
      double total = 0;
      for(double value : values){
         min = Math.min(min, value);
         max = Math.max(max, value);
         total += value;
      }
      double mean = total / values.length;
      return mean == 0 ? 0 : (max - min) / mean;
   }

   private static String format(double value){
      return value == Math.rint(value) ? String.format(Locale.ROOT, "%.0f", value) : String.format(Locale.ROOT, "%.3f", value);
   }

   private static void checkRepeats(Map<String, List<Map<String, String>[]>> results, String scenario, String metricName, double allowedSpread){
      if(!results.containsKey(scenario)) return;
      Metric metric = METRICS.stream().filter(candidate -> candidate.name().equals(metricName)).findFirst().orElseThrow();
      double[] values = values(results.get(scenario), metric);
      check(values != null, scenario + " recorded no " + metricName);
      check(spread(values) <= allowedSpread, scenario + " should repeat its " + metricName + " to within " + allowedSpread * 100
            + "%, but the runs gave " + java.util.Arrays.toString(values));
   }

   // ─── Files ──────────────────────────────────────────────────────────

   private static List<Path> list(Path folder){
      if(!Files.isDirectory(folder)) return new ArrayList<>();
      try(Stream<Path> files = Files.list(folder)){
         return new ArrayList<>(files.toList());
      }catch(IOException e){
         throw new AssertionError("could not list " + folder, e);
      }
   }

   private static Path only(List<Path> files, String scenario, boolean client){
      List<Path> found = files.stream().filter(file -> {
         String name = file.getFileName().toString();
         return name.startsWith("bench-" + scenario + "-") && name.contains("-client-") == client;
      }).toList();
      check(found.size() == 1, "expected one new " + (client ? "client" : "server") + " result for " + scenario + ", found " + found);
      return found.getFirst();
   }

   /** The file as {@code "section,name" -> value}. */
   private static Map<String, String> readCsv(Path path){
      Map<String, String> rows = new HashMap<>();
      try{
         for(String line : Files.readAllLines(path)){
            int split = line.lastIndexOf(',');
            rows.put(line.substring(0, split), line.substring(split + 1));
         }
      }catch(IOException e){
         throw new AssertionError("could not read " + path, e);
      }
      return rows;
   }

   private static void check(boolean condition, String message){
      if(!condition){
         throw new AssertionError(message);
      }
   }
}

package net.borisshoes.pulsenet.gametest;

import eu.pb4.sgui.api.ClickType;
import eu.pb4.sgui.api.SguiUtils;
import eu.pb4.sgui.api.gui.SlotBasedGui;
import net.borisshoes.pulsenet.PulseConfig;
import net.borisshoes.pulsenet.PulseNet;
import net.borisshoes.pulsenet.feature.Feature;
import net.borisshoes.pulsenet.feature.Features;
import net.borisshoes.pulsenet.feature.Preset;
import net.borisshoes.pulsenet.gui.PulseConfigGui;
import net.borisshoes.pulsenet.network.probe.PacketSources;
import net.borisshoes.pulsenet.network.protocol.PulseProtocol;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.inventory.ContainerInput;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * A real client joins a real dedicated server over a socket, and both ends of the probe are checked:
 * the handshake, the server's counters, the client's counters, and the report that carries the
 * client's numbers back.
 * <p>
 * Run with {@code gradlew runClientGameTest}. It opens a game window for about a minute.
 */
public class ProbeEndToEndTest implements FabricClientGameTest {
   
   private static final String LABEL = "gametest";
   private static final int PARTICLES = 20;
   
   @Override
   public void runTest(ClientGameTestContext context){
      // The other two tests are asked for by name and run by themselves
      if(Boolean.getBoolean(BenchScenariosTest.ENABLED) || Boolean.getBoolean(JfrCrossCheckTest.ENABLED)) return;
      
      Path folder = FabricLoader.getInstance().getGameDir().resolve("pulsenet-probe");
      deleteOldResults(folder);
      
      ServerStart.checkEula();
      try(TestDedicatedServerContext server = context.worldBuilder().createServer(ServerStart.properties());
          TestDedicatedServerConnection connection = server.connect()){
         connection.waitForChunksRender();
         context.waitTicks(20);
         
         double volume = context.computeOnClient(client -> client.options.getSoundSourceOptionInstance(SoundSource.MASTER).get());
         check(volume == 0.0, "the test client is not muted (master volume " + volume + ")");
         
         boolean greeted = server.computeOnServer(minecraftServer -> PulseProtocol.hasPulseNet(minecraftServer.getPlayerList().getPlayers().getFirst()));
         check(greeted, "the server never learned that this client has PulseNet");
         
         // A fresh window on both ends, then some traffic to fill it: a teleport loads new chunks
         server.runCommand("pulse probe reset");
         // The client starts its new window when its main thread gets to the request, so let it
         context.waitTicks(5);
         // Creative, so the fall that follows does not kill the player: a dead player cannot have a menu open
         server.runCommand("gamemode creative @a");
         server.runCommand("tp @a 400 100 400");
         // The client has to act on the teleport and draw a frame from the new spot before anything else:
         // it judges a particle's distance from where its camera was at the last frame
         context.waitTicks(10);
         connection.waitForChunksRender();
         
         // Switched on directly and not through the setting, which would be saved for the runs after this one
         server.runOnServer(minecraftServer -> PacketSources.setEnabled(true));
         // One packet per point and nothing in between, the way BorisLib draws a line
         // They are placed beside the player, wherever the fall after the teleport has taken them: the
         // client throws away ordinary particles more than 32 blocks from its camera
         server.runOnServer(minecraftServer -> {
            ServerPlayer target = minecraftServer.getPlayerList().getPlayers().getFirst();
            for(int i = 0; i < PARTICLES; i++){
               target.level().sendParticles(ParticleTypes.END_ROD, target.getX() + i * 0.1, target.getY() + 1, target.getZ() + 2, 1, 0, 0, 0, 0);
            }
         });
         context.waitTicks(40);
         
         String player = server.computeOnServer(minecraftServer -> minecraftServer.getPlayerList().getPlayers().getFirst().getPlainTextName());
         server.runCommand("pulse probe sizing");
         server.runCommand("pulse probe sources");
         server.runCommand("pulse probe player " + player);
         server.runCommand("pulse probe dump " + LABEL);
         context.runOnClient(client -> client.getConnection().sendCommand("pulseclient probe dump " + LABEL + "own"));
         context.waitTicks(40);
         server.runOnServer(minecraftServer -> PacketSources.setEnabled(false));
         
         // The presets, through the command a server admin would use
         check(server.computeOnServer(minecraftServer -> Preset.current(Features.all())) == Preset.MAX_PERFORMANCE, "a new install is not on maxPerformance");
         check(server.computeOnServer(minecraftServer -> Features.all().stream().allMatch(Feature::isActive)), "a new install has a feature off");
         server.runCommand("pulse preset");
         server.runCommand("pulse clients");
         check(server.computeOnServer(minecraftServer -> PulseProtocol.playersWithPulseNet(minecraftServer).size()) == 1, "the one client, which has PulseNet, was not counted");
         server.runCommand("pulse preset allDisabled");
         check(server.computeOnServer(minecraftServer -> Features.all().stream().noneMatch(Feature::isActive)), "allDisabled left a feature on");
         server.runCommand("pulse preset minimalImpact");
         check(server.computeOnServer(minecraftServer -> Preset.current(Features.all())) == Preset.MINIMAL_IMPACT, "minimalImpact was not loaded");
         check(server.computeOnServer(minecraftServer -> !Features.THIN_MOB_VELOCITY.isActive() && Features.LAZY_PACKET_SUBMISSION.isActive()),
               "minimalImpact runs the wrong features");
         server.runCommand("pulse preset maxPerformance");
         check(server.computeOnServer(minecraftServer -> Features.all().stream().allMatch(Feature::isActive)), "maxPerformance left a feature off");
         server.runCommand("pulse features");
         
         // The settings screen: opened for the player, clicked the way a player clicks, and looked at
         // Without permission every button is shown and none can be clicked
         server.runCommand("execute as " + player + " run pulse gui");
         context.waitTicks(10);
         clickGui(server, 10, false);
         check(server.computeOnServer(minecraftServer -> Features.all().getFirst().isActive()), "a player without permission changed a feature");
         server.runOnServer(minecraftServer -> SguiUtils.getCurrentGui(minecraftServer.getPlayerList().getPlayers().getFirst()).close());
         server.runCommand("op " + player);
         context.waitTicks(10);
         server.runCommand("execute as " + player + " run pulse gui");
         context.waitTicks(20);
         check(server.computeOnServer(minecraftServer -> SguiUtils.getCurrentGui(minecraftServer.getPlayerList().getPlayers().getFirst()) instanceof PulseConfigGui),
               "/pulse gui did not open the settings screen: " + server.computeOnServer(minecraftServer -> {
                  ServerPlayer opener = minecraftServer.getPlayerList().getPlayers().getFirst();
                  return "menu " + opener.containerMenu.getClass().getName() + ", dead " + opener.isDeadOrDying() + ", health " + opener.getHealth();
               }));
         check(context.computeOnClient(client -> client.gui.screen() != null), "the client shows no screen for the settings");
         context.takeScreenshot("pulsenet-settings");
         // Tooltips for the icon, two features and a setting. A slot is 36 pixels at the test window's size
         int[] hovered = {4, 10, 15, 42};
         for(int slot : hovered){
            context.getInput().setCursorPos(282 + 36 * (slot % 9), 69 + 36 * (slot / 9));
            context.waitTicks(2);
            context.takeScreenshot("pulsenet-settings-tooltip-" + slot);
         }
         // Slot 10 is the first feature, slot 1 the minimalImpact preset, slot 28 the first other setting (a switch)
         clickGui(server, 10, false);
         check(server.computeOnServer(minecraftServer -> !Features.all().getFirst().isActive()), "clicking a feature did not turn it off");
         clickGui(server, 10, false);
         check(server.computeOnServer(minecraftServer -> Features.all().getFirst().isActive()), "clicking it again did not turn it back on");
         clickGui(server, 1, false);
         check(server.computeOnServer(minecraftServer -> Preset.current(Features.all())) == Preset.MINIMAL_IMPACT, "clicking a preset did not load it");
         clickGui(server, 2, false);
         check(server.computeOnServer(minecraftServer -> Preset.current(Features.all())) == Preset.MAX_PERFORMANCE, "clicking maxPerformance did not load it");
         boolean probeWasOn = server.computeOnServer(minecraftServer -> PulseNet.CONFIG.getBoolean(PulseConfig.PROBE_ENABLED));
         clickGui(server, 28, false);
         check(server.computeOnServer(minecraftServer -> PulseNet.CONFIG.getBoolean(PulseConfig.PROBE_ENABLED)) != probeWasOn, "clicking a switch did not flip it");
         clickGui(server, 28, true);
         check(server.computeOnServer(minecraftServer -> PulseNet.CONFIG.getBoolean(PulseConfig.PROBE_ENABLED)), "right click did not reset the switch to its default");
         context.waitTicks(10);
         context.takeScreenshot("pulsenet-settings-after-clicks");
         server.runOnServer(minecraftServer -> SguiUtils.getCurrentGui(minecraftServer.getPlayerList().getPlayers().getFirst()).close());
         context.waitTicks(10);
      }
      
      Map<String, String> serverCsv = readCsv(only(folder, name -> name.startsWith(LABEL + "-") && !name.contains("-client")));
      check(positive(serverCsv, "wire,bytes"), "the server measured no bytes on the wire");
      check(positive(serverCsv, "chunks,encoded"), "the server encoded no chunks");
      check(positive(serverCsv, "chunks,acks"), "the server saw no chunk batch acknowledgements");
      check(positive(serverCsv, "small_packets,count"), "the server counted no packets below the compression threshold");
      check(positive(serverCsv, "backlog,tick_samples"), "the server never sampled its backlog");
      check(positive(serverCsv, "particle_setting_players,all"), "the player was not filed under a particle setting");
      // The game adds a particle or two of its own, such as the dust when the player lands
      check(number(serverCsv, "particles,packets") >= PARTICLES, "the server counted only " + serverCsv.get("particles,packets") + " particle packets");
      check(number(serverCsv, "particles,packets_in_runs") >= PARTICLES, "the particles were not seen as one run: " + serverCsv.get("particles,packets_in_runs"));
      check(number(serverCsv, "particle_runs,16-31") == 1, "the run of " + PARTICLES + " particles landed in the wrong band");
      
      // This test's own code is not a mod to the tracker, so the particles above are vanilla's
      check(number(serverCsv, "source_type_packets,minecraft:ServerLevel | ClientboundLevelParticlesPacket") >= PARTICLES,
            "the particles were not filed under the vanilla class that sent them: " + sourceRows(serverCsv));
      check(number(serverCsv, "sources,stacks_read") > 0, "no call stacks were read");
      
      Map<String, String> clientCsv = readCsv(only(folder, name -> name.startsWith(LABEL + "-") && name.contains("-client-")));
      checkClientCsv(clientCsv, "the report the server asked for");
      check(number(clientCsv, "particles,max_alive") >= PARTICLES, "the client saw " + clientCsv.get("particles,max_alive") + " particles alive, fewer than were sent");
      // Both ends count the same chunk bytes: the server as it encodes them, the client as it decodes them
      check(number(serverCsv, "packet_bytes,ClientboundLevelChunkWithLightPacket") == number(clientCsv, "packet_bytes,ClientboundLevelChunkWithLightPacket"),
            "the server and the client disagree about how many chunk bytes were sent");
      checkClientCsv(readCsv(only(folder, name -> name.startsWith(LABEL + "own-"))), "the client's own dump");
   }
   
   private static String sourceRows(Map<String, String> csv){
      StringBuilder out = new StringBuilder();
      csv.forEach((key, value) -> {
         if(key.startsWith("source")) out.append("\n").append(key).append(" = ").append(value);
      });
      return out.toString();
   }
   
   private static void clickGui(TestServerContext server, int slot, boolean rightClick){
      server.runOnServer(minecraftServer -> {
         // What sgui calls when the click packet arrives
         SlotBasedGui gui = (SlotBasedGui) SguiUtils.getCurrentGui(minecraftServer.getPlayerList().getPlayers().getFirst());
         gui.click(slot, rightClick ? ClickType.MOUSE_RIGHT : ClickType.MOUSE_LEFT, ContainerInput.PICKUP);
      });
   }
   
   private static void checkClientCsv(Map<String, String> csv, String which){
      check(positive(csv, "frames,count"), which + " has no frames");
      check(positive(csv, "packet_handling,packets"), which + " has no handled packets");
      check(positive(csv, "network_thread,bytes"), which + " has no bytes from the network thread");
      check(positive(csv, "network_thread,packets_decoded"), which + " has no decoded packets");
      check(positive(csv, "chunks,batches"), which + " has no chunk batches");
      check(csv.containsKey("chunk_batch_millis,0"), which + " has no chunk batch samples");
      check(csv.containsKey("particles,max_alive"), which + " has no particle numbers");
   }
   
   private static void check(boolean condition, String message){
      if(!condition){
         throw new AssertionError(message);
      }
   }
   
   private static boolean positive(Map<String, String> csv, String key){
      return number(csv, key) > 0;
   }
   
   /**
    * The value of a row, or -1 if the file has no such row.
    */
   private static double number(Map<String, String> csv, String key){
      String value = csv.get(key);
      return value == null ? -1 : Double.parseDouble(value);
   }
   
   private static Path only(Path folder, java.util.function.Predicate<String> matches){
      try(Stream<Path> files = Files.list(folder)){
         List<Path> found = files.filter(file -> matches.test(file.getFileName().toString())).toList();
         check(found.size() == 1, "expected one matching result file in " + folder + ", found " + found);
         return found.getFirst();
      }catch(IOException e){
         throw new AssertionError("could not list " + folder, e);
      }
   }
   
   /**
    * The file as {@code "section,name" -> value}.
    */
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
   
   private static void deleteOldResults(Path folder){
      if(!Files.isDirectory(folder)) return;
      try(Stream<Path> files = Files.list(folder)){
         for(Path file : files.filter(file -> file.getFileName().toString().startsWith(LABEL)).toList()){
            Files.delete(file);
         }
      }catch(IOException e){
         throw new AssertionError("could not clear old results in " + folder, e);
      }
   }
}

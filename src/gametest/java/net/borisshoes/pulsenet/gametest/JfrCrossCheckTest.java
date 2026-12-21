package net.borisshoes.pulsenet.gametest;

import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordingFile;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;

/**
 * Checks the probe against a counter we did not write. Vanilla's own flight recorder
 * ({@code /jfr start}) logs every packet the encoder writes, with its size. This records the same
 * stretch of play with both and compares them packet type by packet type.
 * <p>
 * Run with {@code gradlew runClientGameTest -Pjfr}. The comparison is written to
 * {@code build/jfr-check/jfr-check.md}.
 */
public class JfrCrossCheckTest implements FabricClientGameTest {
   
   static final String ENABLED = "pulsenet.jfr";
   private static final String OUTPUT = "pulsenet.jfr.out";
   private static final String LABEL = "jfrcheck";
   
   // The probe names a packet by its class, the recorder by its registered id. These are the ones the usual rule misses
   private static final Map<String, String> ODD_NAMES = Map.of(
         "minecraft:move_entity_pos", "Pos",
         "minecraft:move_entity_pos_rot", "PosRot",
         "minecraft:move_entity_rot", "Rot"
   );
   
   @Override
   public void runTest(ClientGameTestContext context){
      if(!Boolean.getBoolean(ENABLED)) return;
      
      Path gameDir = FabricLoader.getInstance().getGameDir();
      Path probeFolder = gameDir.resolve("pulsenet-probe");
      Path debugFolder = gameDir.resolve("debug");
      Path output = Path.of(System.getProperty(OUTPUT, "jfr-check"));
      
      ServerStart.checkEula();
      try(TestDedicatedServerContext server = context.worldBuilder().createServer(ServerStart.properties());
          TestDedicatedServerConnection connection = server.connect()){
         connection.waitForChunksRender();
         context.waitTicks(40);
         
         // Both windows open in the same server task, the recorder's first, so it can only have seen more
         server.runOnServer(minecraftServer -> {
            run(minecraftServer, "jfr start");
            run(minecraftServer, "pulse probe reset");
         });
         context.waitTicks(10);
         
         // A bit of everything: single particles, a new view's worth of chunks, and mobs to track
         for(int i = 0; i < 300; i++){
            server.runCommand("execute at @a run particle minecraft:flame ~ ~1 ~2 0 0 0 0 1 force");
         }
         context.waitTicks(5);
         server.runCommand("execute as @a at @s run tp @s ~600 ~ ~");
         context.waitTicks(100);
         for(int i = 0; i < 20; i++){
            server.runCommand("execute at @a run summon minecraft:cow ~2 ~ ~2");
         }
         context.waitTicks(200);
         
         server.runOnServer(minecraftServer -> {
            run(minecraftServer, "pulse probe dump " + LABEL);
            run(minecraftServer, "jfr stop");
         });
         context.waitTicks(20);
      }
      
      Map<String, long[]> probe = readProbe(newest(probeFolder, name -> name.startsWith(LABEL + "-") && !name.contains("-client-")));
      Map<String, long[]> recorder = readRecording(newest(debugFolder, name -> name.endsWith(".jfr")));
      String report = compare(probe, recorder);
      System.out.println("PULSENET-JFR check\n" + report);
      try{
         Files.createDirectories(output);
         Files.writeString(output.resolve("jfr-check.md"), report);
      }catch(IOException e){
         throw new AssertionError("could not write the comparison to " + output, e);
      }
      
      long[] probeTotal = total(probe);
      long[] recorderTotal = total(recorder);
      check(probeTotal[0] > 1000, "the probe only saw " + probeTotal[0] + " packets, so this compared nothing");
      // The two windows are opened and closed a few microseconds apart, while the network thread keeps encoding
      check(Math.abs(recorderTotal[0] - probeTotal[0]) <= 5, "the probe counted " + probeTotal[0] + " packets and the flight recorder " + recorderTotal[0]);
      for(String type : List.of("ClientboundLevelParticlesPacket", "ClientboundLevelChunkWithLightPacket", "ClientboundAddEntityPacket")){
         long[] ours = probe.get(type);
         long[] theirs = recorder.get(type);
         check(ours != null && theirs != null && ours[0] == theirs[0] && ours[1] == theirs[1],
               "the probe and the flight recorder disagree about " + type);
      }
   }
   
   private static void run(MinecraftServer server, String command){
      server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
   }
   
   // ─── Reading both sides ─────────────────────────────────────────────
   
   /**
    * The probe's CSV as {@code packet name -> [count, bytes]}.
    */
   private static Map<String, long[]> readProbe(Path csv){
      Map<String, long[]> types = new HashMap<>();
      try{
         for(String line : Files.readAllLines(csv)){
            String[] parts = line.split(",");
            if(parts.length != 3) continue;
            if(parts[0].equals("packet_count"))
               types.computeIfAbsent(parts[1], k -> new long[2])[0] = Long.parseLong(parts[2]);
            if(parts[0].equals("packet_bytes"))
               types.computeIfAbsent(parts[1], k -> new long[2])[1] = Long.parseLong(parts[2]);
         }
      }catch(IOException e){
         throw new AssertionError("could not read " + csv, e);
      }
      return types;
   }
   
   /**
    * The recording's clientbound play packets as {@code probe-style packet name -> [count, bytes]}.
    */
   private static Map<String, long[]> readRecording(Path recording){
      Map<String, long[]> types = new HashMap<>();
      try{
         for(RecordedEvent event : RecordingFile.readAllEvents(recording)){
            if(!event.getEventType().getName().equals("minecraft.PacketSent")) continue;
            // The client shares this JVM, and its own sends are recorded too
            if(!event.getString("packetDirection").equals("clientbound")) continue;
            long[] totals = types.computeIfAbsent(probeName(event.getString("packetId")), k -> new long[2]);
            totals[0]++;
            totals[1] += event.getInt("bytes");
         }
      }catch(IOException e){
         throw new AssertionError("could not read " + recording, e);
      }
      return types;
   }
   
   /**
    * {@code minecraft:level_particles} is {@code ClientboundLevelParticlesPacket} to the probe.
    */
   private static String probeName(String packetId){
      String odd = ODD_NAMES.get(packetId);
      if(odd != null) return odd;
      StringBuilder name = new StringBuilder("Clientbound");
      for(String word : packetId.substring(packetId.indexOf(':') + 1).split("_")){
         name.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
      }
      return name.append("Packet").toString();
   }
   
   // ─── Comparing ──────────────────────────────────────────────────────
   
   private static String compare(Map<String, long[]> probe, Map<String, long[]> recorder){
      // Custom payloads are one type to the recorder and one per channel to the probe
      Map<String, long[]> folded = new HashMap<>();
      probe.forEach((name, totals) -> {
         long[] into = folded.computeIfAbsent(name.startsWith("ClientboundCustomPayloadPacket[") ? "ClientboundCustomPayloadPacket" : name, k -> new long[2]);
         into[0] += totals[0];
         into[1] += totals[1];
      });
      
      Map<String, long[][]> rows = new TreeMap<>();
      folded.forEach((name, totals) -> rows.computeIfAbsent(name, k -> new long[2][2])[0] = totals);
      recorder.forEach((name, totals) -> rows.computeIfAbsent(name, k -> new long[2][2])[1] = totals);
      List<Map.Entry<String, long[][]>> sorted = new ArrayList<>(rows.entrySet());
      sorted.sort((a, b) -> Long.compare(Math.max(b.getValue()[0][1], b.getValue()[1][1]), Math.max(a.getValue()[0][1], a.getValue()[1][1])));
      
      StringBuilder out = new StringBuilder();
      out.append("# The probe against vanilla's flight recorder\n\n");
      out.append("Clientbound play packets over the same stretch of play. The recorder's window opens a moment before the probe's and closes a moment after.\n\n");
      out.append("| Packet | Probe count | Recorder count | Probe bytes | Recorder bytes | Same |\n|---|---:|---:|---:|---:|:--:|\n");
      int same = 0;
      for(Map.Entry<String, long[][]> row : sorted){
         long[] ours = row.getValue()[0];
         long[] theirs = row.getValue()[1];
         boolean equal = ours[0] == theirs[0] && ours[1] == theirs[1];
         if(equal) same++;
         out.append(String.format(Locale.ROOT, "| %s | %d | %d | %d | %d | %s |%n", row.getKey(), ours[0], theirs[0], ours[1], theirs[1], equal ? "yes" : "**no**"));
      }
      long[] ours = total(folded);
      long[] theirs = total(recorder);
      out.append(String.format(Locale.ROOT, "| **Total** | %d | %d | %d | %d | %s |%n", ours[0], theirs[0], ours[1], theirs[1], ours[0] == theirs[0] && ours[1] == theirs[1] ? "yes" : "**no**"));
      out.append(String.format(Locale.ROOT, "%n%d of %d packet types agree exactly on count and bytes.%n", same, sorted.size()));
      out.append("\nA custom payload the recorder has and the probe does not is expected: `/pulse probe dump` takes the server's numbers and then asks the client for its own, and that request is a custom payload.\n");
      return out.toString();
   }
   
   private static long[] total(Map<String, long[]> types){
      long[] total = new long[2];
      types.values().forEach(totals -> {
         total[0] += totals[0];
         total[1] += totals[1];
      });
      return total;
   }
   
   // ─── Files ──────────────────────────────────────────────────────────
   
   private static Path newest(Path folder, java.util.function.Predicate<String> matches){
      try(Stream<Path> files = Files.list(folder)){
         return files.filter(file -> matches.test(file.getFileName().toString()))
               .max((a, b) -> Long.compare(a.toFile().lastModified(), b.toFile().lastModified()))
               .orElseThrow(() -> new AssertionError("nothing matching in " + folder));
      }catch(IOException e){
         throw new AssertionError("could not list " + folder, e);
      }
   }
   
   private static void check(boolean condition, String message){
      if(!condition){
         throw new AssertionError(message);
      }
   }
}

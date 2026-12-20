package net.borisshoes.pulsenet.utils;

import net.borisshoes.pulsenet.PulseNet;
import net.borisshoes.pulsenet.accessors.ConnectionAccessor;
import net.borisshoes.pulsenet.accessors.ListenerAccessor;
import net.borisshoes.pulsenet.network.ClientReports;
import net.borisshoes.pulsenet.network.probe.ClientProbeSnapshot;
import net.borisshoes.pulsenet.network.probe.ConnectionProbe;
import net.borisshoes.pulsenet.network.probe.PacketProbe;
import net.borisshoes.pulsenet.network.probe.ProbeSnapshot;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

public class ProbeUtils {
   
   public static ProbeSnapshot serverSnapshot(MinecraftServer server){
      ProbeSnapshot snapshot = PacketProbe.snapshot();
      for(ServerPlayer player : server.getPlayerList().getPlayers()){
         ConnectionProbe probe = probeOf(player);
         if(probe == null) continue;
         long[] particles = probe.particleTotals();
         snapshot.addParticleSetting(player.clientInformation().particleStatus().name().toLowerCase(Locale.ROOT), particles[0], particles[1]);
      }
      return snapshot;
   }
   
   public static @Nullable ConnectionProbe probeOf(ServerPlayer player){
      return ((ConnectionAccessor) ((ListenerAccessor) player.connection).pulsenet$getConnection()).pulsenet$getProbe();
   }
   
   public static int write(MinecraftServer server, String label, Map<String, String> notes,
                           Consumer<Component> feedback, Consumer<Component> failure, Runnable onClientReport){
      String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS"));
      Path folder = FabricLoader.getInstance().getGameDir().resolve("pulsenet-probe");
      Path path = folder.resolve(label + "-" + time + ".csv");
      try{
         ProbeSnapshot snapshot = serverSnapshot(server);
         notes.forEach(snapshot::addNote);
         snapshot.writeCsv(path, label);
      }catch(IOException e){
         PulseNet.log(2, "Failed to write probe results: " + e);
         failure.accept(Component.translatable("command.pulsenet.probe.dump_failed", e.getMessage()));
         return -1;
      }
      feedback.accept(Component.translatable("command.pulsenet.probe.dumped", path.toString()).withStyle(ChatFormatting.GREEN));
      
      int asked = 0;
      for(ServerPlayer player : server.getPlayerList().getPlayers()){
         String name = player.getPlainTextName().replaceAll("[^A-Za-z0-9_.-]", "_");
         Path clientPath = folder.resolve(label + "-" + time + "-client-" + name + ".csv");
         boolean sent = ClientReports.request(player, clientSnapshot -> {
            try{
               clientSnapshot.writeCsv(clientPath, label, name);
               feedback.accept(Component.translatable("command.pulsenet.probe.dumped_client", name, clientPath.toString()).withStyle(ChatFormatting.GREEN));
            }catch(IOException e){
               PulseNet.log(2, "Failed to write client probe results: " + e);
               failure.accept(Component.translatable("command.pulsenet.probe.dump_failed", e.getMessage()));
            }
            onClientReport.run();
         });
         if(sent) asked++;
      }
      return asked;
   }
   
   public static List<Component> clientLines(ClientProbeSnapshot snapshot){
      List<Component> lines = new ArrayList<>();
      lines.add(Component.translatable("command.pulsenet.probe.client.window", decimal(snapshot.elapsedSeconds())).withStyle(ChatFormatting.GRAY));
      lines.add(Component.translatable("command.pulsenet.probe.client.frames",
            decimal(snapshot.framesPerSecond()), decimal(snapshot.averageFrameMillis()), decimal(snapshot.maxFrameMillis())).withStyle(ChatFormatting.WHITE));
      lines.add(Component.literal("  " + snapshot.frameHistogram()).withStyle(ChatFormatting.GRAY));
      lines.add(Component.translatable("command.pulsenet.probe.client.handling",
            decimal(snapshot.averageHandleMillis()), decimal(snapshot.maxHandleMillis()),
            decimal(snapshot.averagePacketsPerFrame()), snapshot.maxPacketsInFrame()).withStyle(ChatFormatting.AQUA));
      lines.add(Component.translatable("command.pulsenet.probe.client.network",
            decimal(snapshot.netKilobytesPerSecond()), decimal(snapshot.netThreadPercent())).withStyle(ChatFormatting.AQUA));
      lines.add(Component.translatable("command.pulsenet.probe.client.particles",
            decimal(snapshot.averageParticles()), snapshot.maxParticles()).withStyle(ChatFormatting.YELLOW));
      if(snapshot.chunkBatchCount() > 0){
         lines.add(Component.translatable("command.pulsenet.probe.client.chunks",
               snapshot.chunkBatchCount(), snapshot.chunkBatchChunks(), decimal(snapshot.averageChunkMillis()),
               decimal(snapshot.lastDesiredChunksPerTick()), decimal(snapshot.minDesiredChunksPerTick())).withStyle(ChatFormatting.GREEN));
      }
      return lines;
   }
   
   public static String decimal(double value){
      return Double.isNaN(value) ? "-" : String.format("%.2f", value);
   }
}

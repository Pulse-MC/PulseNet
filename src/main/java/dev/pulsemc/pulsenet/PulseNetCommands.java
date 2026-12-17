package dev.pulsemc.pulsenet;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import dev.pulsemc.pulsenet.mixins.PlayerChunkSenderAccessor;
import dev.pulsemc.pulsenet.network.ConnectionAccess;
import dev.pulsemc.pulsenet.network.Metrics;
import dev.pulsemc.pulsenet.network.MetricsBar;
import dev.pulsemc.pulsenet.network.PacketBuffer;
import dev.pulsemc.pulsenet.network.PacketBufferAccess;
import dev.pulsemc.pulsenet.network.probe.ConnectionProbe;
import dev.pulsemc.pulsenet.network.probe.PacketProbe;
import dev.pulsemc.pulsenet.network.probe.ProbeSnapshot;
import dev.pulsemc.pulsenet.utils.TextUtils;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionLevel;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static net.minecraft.commands.arguments.StringArgument.*;
import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

public class PulseNetCommands {

   private static final int PROBE_TOP_ROWS = 15;

   public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext access, Commands.CommandSelection env){
      dispatcher.register(literal("pulse")
            .requires(PermissionPredicates.require(Identifier.fromNamespaceAndPath(PulseNet.MOD_ID, "pulse"), PermissionLevel.ALL))
            .executes(PulseNetCommands::getVersion)
            .then(literal("reload")
                  .requires(PermissionPredicates.require(Identifier.fromNamespaceAndPath(PulseNet.MOD_ID, "reload"), PermissionLevel.GAMEMASTERS))
                  .executes(PulseNetCommands::reloadConfig))
            .then(literal("netstats")
                  .requires(PermissionPredicates.require(Identifier.fromNamespaceAndPath(PulseNet.MOD_ID, "netstats"), PermissionLevel.GAMEMASTERS))
                  .executes(ctx -> sendStats(ctx, "all"))
                  .then(literal("bar")
                        .requires(PermissionPredicates.require(Identifier.fromNamespaceAndPath(PulseNet.MOD_ID, "netstats.bar"), PermissionLevel.GAMEMASTERS))
                        .executes(PulseNetCommands::toggleBar))
                  .then(literal("reset")
                        .requires(PermissionPredicates.require(Identifier.fromNamespaceAndPath(PulseNet.MOD_ID, "netstats.reset"), PermissionLevel.GAMEMASTERS))
                        .executes(PulseNetCommands::resetStats))
                   .then(argument("type", word())
                         .suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> {
                            builder.suggest("network");
                            builder.suggest("cpu");
                            builder.suggest("ram");
                            builder.suggest("all");
                            return builder.buildFuture();
                         }))
                         .executes(ctx -> sendStats(ctx, getString(ctx, "type")))))
            .then(literal("packetNames")
                  .requires(PermissionPredicates.require(Identifier.fromNamespaceAndPath(PulseNet.MOD_ID, "packetnames"), PermissionLevel.GAMEMASTERS))
                  .executes(PulseNetCommands::listAllPacketNames)
                  .then(literal("classes")
                        .executes(PulseNetCommands::listPacketClasses))
                  .then(literal("channels")
                        .executes(PulseNetCommands::listPacketChannels))
                  .then(literal("reset")
                        .executes(PulseNetCommands::resetPacketNames)))
            .then(literal("probe")
                  .requires(PermissionPredicates.require(Identifier.fromNamespaceAndPath(PulseNet.MOD_ID, "probe"), PermissionLevel.GAMEMASTERS))
                  .executes(PulseNetCommands::sendProbeOverview)
                  .then(literal("top")
                        .executes(ctx -> sendProbeTop(ctx, true))
                        .then(literal("bytes")
                              .executes(ctx -> sendProbeTop(ctx, true)))
                        .then(literal("count")
                              .executes(ctx -> sendProbeTop(ctx, false))))
                  .then(literal("player")
                        .then(argument("player", EntityArgument.player())
                              .executes(ctx -> sendProbePlayer(ctx, EntityArgument.getPlayer(ctx, "player")))))
                  .then(literal("reset")
                        .executes(PulseNetCommands::resetProbe))
                  .then(literal("dump")
                        .executes(ctx -> dumpProbe(ctx, "probe"))
                        .then(argument("label", word())
                              .executes(ctx -> dumpProbe(ctx, getString(ctx, "label"))))))
      );
      dispatcher.register(PulseNet.CONFIG.generateCommand("pulse","config"));
   }
   
   private static int getVersion(CommandContext<CommandSourceStack> context){
      context.getSource().sendSuccess(() -> Component.literal("PulseMC-Fabric " + FabricLoader.getInstance().getModContainer(PulseNet.MOD_ID).get().getMetadata().getVersion().getFriendlyString()), false);
      return 1;
   }
   
   // ─── Network Optimization Commands ──────────────────────────────────
   
   private static int reloadConfig(CommandContext<CommandSourceStack> context){
      if(PulseNet.CONFIG != null){
         PulseNet.CONFIG.read();
         PulseNet.CONFIG.save();
      }
      PacketBuffer.reload();
      Metrics.reload();
      MetricsBar.reload();
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.reload.success").withStyle(ChatFormatting.GREEN), true);
      return 1;
   }
   
   private static int toggleBar(CommandContext<CommandSourceStack> context){
      ServerPlayer player = context.getSource().getPlayer();
      if(player == null){
         context.getSource().sendFailure(Component.translatable("text.pulsenet.must_be_executed_by_player"));
         return 0;
      }
      boolean showing = MetricsBar.toggle(player);
      if(showing){
         context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.netstats.bar.enabled").withStyle(ChatFormatting.GREEN), false);
      }else{
         context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.netstats.bar.disabled").withStyle(ChatFormatting.YELLOW), false);
      }
      return 1;
   }
   
   private static int sendStats(CommandContext<CommandSourceStack> context, String type){
      switch(type.toLowerCase(Locale.ROOT)){
         case "network" -> sendNetworkStats(context);
         case "cpu" -> sendCpuStats(context);
         case "ram" -> sendRamStats(context);
         case "all" -> {
            sendNetworkStats(context);
            sendCpuStats(context);
            sendRamStats(context);
         }
         default -> context.getSource().sendFailure(Component.translatable("command.pulsenet.netstats.unknown_type", type));
      }
      return 1;
   }
   
   private static void sendNetworkStats(CommandContext<CommandSourceStack> context){
      long logical = (long) Metrics.ppsLogical;
      long physical = (long) Metrics.ppsPhysical;
      long saved = logical - physical;
      String savePct = String.format("%.1f", logical > 0 ? (saved * 100.0 / logical) : 0);
      
      double speed = Metrics.networkSpeedKbs;
      String speedStr = speed > 1024 ? String.format("%.2f MB/s", speed / 1024.0) : String.format("%.1f KB/s", speed);
      
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.netstats.network.header").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.netstats.network.pps_logical", logical).withStyle(ChatFormatting.WHITE), false);
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.netstats.network.pps_physical", physical).withStyle(ChatFormatting.AQUA), false);
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.netstats.network.calls_saved", saved, savePct).withStyle(ChatFormatting.GREEN), false);
      context.getSource().sendSuccess(() -> Component.empty(), false);
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.netstats.network.bandwidth", speedStr).withStyle(ChatFormatting.WHITE), false);
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.netstats.network.optimized_chunks", Metrics.optimizedChunks.get()).withStyle(ChatFormatting.YELLOW), false);
      context.getSource().sendSuccess(() -> Component.empty(), false);
      long wqQueued = (long) Metrics.writeQueuedPps;
      long wqTasks = (long) Metrics.eventLoopTasksPps;
      long wqSaved = (long) Metrics.savedTasksPps;
      long wqTotalSaved = Metrics.totalSavedTasks.get();
      String wqTotalStr = TextUtils.readableLong(wqTotalSaved);
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.netstats.network.write_queue_header").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.netstats.network.write_queue_rate", wqQueued, wqTasks).withStyle(ChatFormatting.WHITE), false);
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.netstats.network.write_queue_saved", wqSaved, wqTotalStr).withStyle(ChatFormatting.GREEN), false);
   }
   
   private static void sendCpuStats(CommandContext<CommandSourceStack> context){
      String current = String.format("%.2f", Metrics.cpuUsage);
      String vanilla = String.format("%.2f", Metrics.vanillaCpuEst);
      String delta = String.format("%.3f", Metrics.vanillaCpuEst - Metrics.cpuUsage);
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.netstats.cpu.header").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.netstats.cpu.current", current).withStyle(ChatFormatting.WHITE), false);
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.netstats.cpu.vanilla_est", vanilla).withStyle(ChatFormatting.WHITE), false);
      context.getSource().sendSuccess(() -> Component.empty(), false);
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.netstats.cpu.efficiency", delta).withStyle(ChatFormatting.GREEN), false);
   }
   
   private static void sendRamStats(CommandContext<CommandSourceStack> context){
      long savedBytes = Metrics.savedAllocationsBytes.get();
      String savedStr;
      if(savedBytes > 1024 * 1024 * 1024){
         savedStr = String.format("%.2f GB", savedBytes / (1024.0 * 1024.0 * 1024.0));
      }else if(savedBytes > 1024 * 1024){
         savedStr = String.format("%.0f MB", savedBytes / (1024.0 * 1024.0));
      }else if(savedBytes > 1024){
         savedStr = String.format("%.0f KB", savedBytes / 1024.0);
      }else{
         savedStr = savedBytes + " B";
      }
      
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.netstats.ram.header").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.netstats.ram.saved", savedStr).withStyle(ChatFormatting.WHITE), false);
   }
   
   private static int resetStats(CommandContext<CommandSourceStack> context){
      Metrics.reset();
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.netstats.reset.success").withStyle(ChatFormatting.GREEN), true);
      return 1;
   }
   
   // ─── Packet Name Observation Commands ───────────────────────────────
   
   private static int listAllPacketNames(CommandContext<CommandSourceStack> context){
      listPacketClasses(context);
      listPacketChannels(context);
      return 1;
   }
   
   private static int listPacketClasses(CommandContext<CommandSourceStack> context){
      Set<String> names = PacketBuffer.getObservedClassNames();
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.packetnames.header_classes").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.packetnames.count", names.size()).withStyle(ChatFormatting.GRAY), false);
      if(names.isEmpty()){
         context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.packetnames.empty").withStyle(ChatFormatting.DARK_GRAY), false);
      }else{
         for(String name : names){
            context.getSource().sendSuccess(() -> Component.literal("  " + name).withStyle(ChatFormatting.WHITE), false);
         }
      }
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.packetnames.hint_classes").withStyle(ChatFormatting.DARK_AQUA), false);
      return 1;
   }
   
   private static int listPacketChannels(CommandContext<CommandSourceStack> context){
      Set<String> channels = PacketBuffer.getObservedChannelIds();
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.packetnames.header_channels").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.packetnames.count", channels.size()).withStyle(ChatFormatting.GRAY), false);
      if(channels.isEmpty()){
         context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.packetnames.empty").withStyle(ChatFormatting.DARK_GRAY), false);
      }else{
         for(String channel : channels){
            context.getSource().sendSuccess(() -> Component.literal("  " + channel).withStyle(ChatFormatting.WHITE), false);
         }
      }
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.packetnames.hint_channels").withStyle(ChatFormatting.DARK_AQUA), false);
      return 1;
   }
   
   private static int resetPacketNames(CommandContext<CommandSourceStack> context){
      PacketBuffer.clearObservedPackets();
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.packetnames.reset").withStyle(ChatFormatting.GREEN), true);
      return 1;
   }

   // ─── Probe Commands ─────────────────────────────────────────────────

   private static int sendProbeOverview(CommandContext<CommandSourceStack> context){
      ProbeSnapshot snapshot = PacketProbe.snapshot();
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.header").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
      sendProbeReport(context, snapshot);
      return 1;
   }

   private static int sendProbePlayer(CommandContext<CommandSourceStack> context, ServerPlayer player){
      ConnectionProbe probe = ((ConnectionAccess) ((PacketBufferAccess) player.connection).pulsenet$getConnection()).pulsenet$getProbe();
      if(probe == null){
         context.getSource().sendFailure(Component.translatable("command.pulsenet.probe.not_probed", player.getName()));
         return 0;
      }
      int pending = ((PlayerChunkSenderAccessor) player.connection.chunkSender).getPendingChunks().size();
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.header_player", player.getName()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
      sendProbeReport(context, PacketProbe.snapshot(probe));
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.chunks_pending", pending).withStyle(ChatFormatting.WHITE), false);
      return 1;
   }

   private static void sendProbeReport(CommandContext<CommandSourceStack> context, ProbeSnapshot snapshot){
      String window = decimal(snapshot.elapsedSeconds());
      String packets = decimal(snapshot.perSecond(snapshot.packets()));
      String encoded = decimal(snapshot.perSecond(snapshot.encodedBytes()) / 1024.0);
      String wire = decimal(snapshot.perSecond(snapshot.wireBytes()) / 1024.0);
      String flushes = decimal(snapshot.perSecond(snapshot.flushCalls()));
      String dataFlushes = decimal(snapshot.perSecond(snapshot.dataFlushes()));
      String perFlush = decimal(snapshot.packetsPerDataFlush());
      String tasks = decimal(snapshot.perSecond(snapshot.offLoopTasks()));
      String waitAverage = decimal(snapshot.averageWaitMillis());
      String waitMax = decimal(snapshot.maxWaitMillis());
      String histogram = snapshot.waitHistogram();
      long chunks = snapshot.chunksEncoded();
      String chunkRate = decimal(snapshot.chunksPerSecondWhileLoading());
      String lastDesired = decimal(snapshot.lastDesiredChunksPerTick());
      String minDesired = decimal(snapshot.minDesiredChunksPerTick());

      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.window", window, snapshot.connections()).withStyle(ChatFormatting.GRAY), false);
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.packets", packets, encoded).withStyle(ChatFormatting.WHITE), false);
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.wire", wire).withStyle(ChatFormatting.WHITE), false);
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.flushes", flushes, dataFlushes, perFlush).withStyle(ChatFormatting.AQUA), false);
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.tasks", tasks).withStyle(ChatFormatting.AQUA), false);
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.wait", waitAverage, waitMax).withStyle(ChatFormatting.YELLOW), false);
      context.getSource().sendSuccess(() -> Component.literal("  " + histogram).withStyle(ChatFormatting.GRAY), false);
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.chunks", chunks, chunkRate).withStyle(ChatFormatting.GREEN), false);
      if(snapshot.chunkAcks() > 0){
         context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.chunks_desired", lastDesired, minDesired, snapshot.chunkAcks()).withStyle(ChatFormatting.GREEN), false);
      }
   }

   private static int sendProbeTop(CommandContext<CommandSourceStack> context, boolean sortByBytes){
      ProbeSnapshot snapshot = PacketProbe.snapshot();
      List<ProbeSnapshot.PacketTypeTotals> types = snapshot.packetTypes(sortByBytes);
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.header_top").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
      for(ProbeSnapshot.PacketTypeTotals type : types.subList(0, Math.min(PROBE_TOP_ROWS, types.size()))){
         String count = decimal(snapshot.perSecond(type.count()));
         String kilobytes = decimal(snapshot.perSecond(type.bytes()) / 1024.0);
         context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.top_row", type.name(), count, kilobytes).withStyle(ChatFormatting.WHITE), false);
      }
      return 1;
   }

   private static int resetProbe(CommandContext<CommandSourceStack> context){
      PacketProbe.reset();
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.reset").withStyle(ChatFormatting.GREEN), true);
      return 1;
   }

   private static int dumpProbe(CommandContext<CommandSourceStack> context, String label){
      String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
      Path path = FabricLoader.getInstance().getGameDir().resolve("pulsenet-probe").resolve(label + "-" + time + ".csv");
      try{
         PacketProbe.snapshot().writeCsv(path, label);
      }catch(IOException e){
         PulseNet.LOGGER.error("Failed to write probe results", e);
         context.getSource().sendFailure(Component.translatable("command.pulsenet.probe.dump_failed", e.getMessage()));
         return 0;
      }
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.dumped", path.toString()).withStyle(ChatFormatting.GREEN), false);
      return 1;
   }

   private static String decimal(double value){
      return Double.isNaN(value) ? "-" : String.format("%.2f", value);
   }
}

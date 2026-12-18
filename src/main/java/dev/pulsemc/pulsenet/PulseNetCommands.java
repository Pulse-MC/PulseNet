package dev.pulsemc.pulsenet;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import dev.pulsemc.pulsenet.feature.Feature;
import dev.pulsemc.pulsenet.feature.Features;
import dev.pulsemc.pulsenet.mixins.PlayerChunkSenderAccessor;
import dev.pulsemc.pulsenet.network.ConnectionAccess;
import dev.pulsemc.pulsenet.network.ListenerAccess;
import dev.pulsemc.pulsenet.network.probe.ConnectionProbe;
import dev.pulsemc.pulsenet.network.probe.PacketProbe;
import dev.pulsemc.pulsenet.network.probe.ProbeSnapshot;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionLevel;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;
import static net.minecraft.commands.arguments.StringArgument.getString;
import static net.minecraft.commands.arguments.StringArgument.word;

public class PulseNetCommands {

   private static final int PROBE_TOP_ROWS = 15;

   public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext access, Commands.CommandSelection env){
      dispatcher.register(literal("pulse")
            .requires(PermissionPredicates.require(Identifier.fromNamespaceAndPath(PulseNet.MOD_ID, "pulse"), PermissionLevel.ALL))
            .executes(PulseNetCommands::getVersion)
            .then(literal("reload")
                  .requires(PermissionPredicates.require(Identifier.fromNamespaceAndPath(PulseNet.MOD_ID, "reload"), PermissionLevel.GAMEMASTERS))
                  .executes(PulseNetCommands::reloadConfig))
            .then(literal("features")
                  .requires(PermissionPredicates.require(Identifier.fromNamespaceAndPath(PulseNet.MOD_ID, "features"), PermissionLevel.GAMEMASTERS))
                  .executes(PulseNetCommands::listFeatures))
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
      dispatcher.register(PulseConfig.get().generateCommand("pulse", "config"));
   }

   private static int getVersion(CommandContext<CommandSourceStack> context){
      context.getSource().sendSuccess(() -> Component.literal("PulseNet " + FabricLoader.getInstance().getModContainer(PulseNet.MOD_ID).get().getMetadata().getVersion().getFriendlyString()), false);
      return 1;
   }

   private static int reloadConfig(CommandContext<CommandSourceStack> context){
      // Reading sets every value again, which is also what brings each feature up to date
      PulseConfig.get().read();
      PulseConfig.get().save();
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.reload.success").withStyle(ChatFormatting.GREEN), true);
      return 1;
   }

   private static int listFeatures(CommandContext<CommandSourceStack> context){
      List<Feature> features = Features.all();
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.features.header").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
      if(features.isEmpty()){
         context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.features.none").withStyle(ChatFormatting.GRAY), false);
      }
      for(Feature feature : features){
         Feature.State state = feature.state();
         String setting = feature.mode().getSerializedName();
         if(state.givesWayTo() != null){
            context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.features.gives_way", feature.id(), state.givesWayTo()).withStyle(ChatFormatting.YELLOW), false);
         }else if(state.active()){
            context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.features.on", feature.id(), setting).withStyle(ChatFormatting.GREEN), false);
         }else{
            context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.features.off", feature.id(), setting).withStyle(ChatFormatting.GRAY), false);
         }
      }
      return features.size();
   }

   // ─── Probe Commands ─────────────────────────────────────────────────

   private static int sendProbeOverview(CommandContext<CommandSourceStack> context){
      ProbeSnapshot snapshot = PacketProbe.snapshot();
      context.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.header").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
      sendProbeReport(context, snapshot);
      return 1;
   }

   private static int sendProbePlayer(CommandContext<CommandSourceStack> context, ServerPlayer player){
      ConnectionProbe probe = ((ConnectionAccess) ((ListenerAccess) player.connection).pulsenet$getConnection()).pulsenet$getProbe();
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

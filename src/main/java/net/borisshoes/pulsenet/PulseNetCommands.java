package net.borisshoes.pulsenet;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.borisshoes.pulsenet.bench.BenchRunner;
import net.borisshoes.pulsenet.bench.Scenario;
import net.borisshoes.pulsenet.feature.Feature;
import net.borisshoes.pulsenet.feature.Features;
import net.borisshoes.pulsenet.feature.Preset;
import net.borisshoes.pulsenet.gui.PulseConfigGui;
import net.borisshoes.pulsenet.mixins.PlayerChunkSenderAccessor;
import net.borisshoes.pulsenet.network.ClientReports;
import net.borisshoes.pulsenet.network.NetworkThreads;
import net.borisshoes.pulsenet.network.probe.*;
import net.borisshoes.pulsenet.network.protocol.PulseProtocol;
import net.borisshoes.pulsenet.utils.ProbeUtils;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

import static net.borisshoes.pulsenet.PulseNet.CONFIG;

public class PulseNetCommands {
   
   private static final int PROBE_TOP_ROWS = 15;
   private static final int PROBE_SOURCE_ROWS = 10;
   
   public static int listPresets(CommandContext<CommandSourceStack> ctx){
      CommandSourceStack source = ctx.getSource();
      Preset current = Preset.current(Features.all());
      source.sendSuccess(() -> Component.translatable("command.pulsenet.preset.header").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
      for(Preset preset : Preset.values()){
         StringBuilder runs = new StringBuilder();
         for(Feature feature : Features.all()){
            if(preset == Preset.ALL_DISABLED || Preset.of(feature) != preset) continue;
            if(!runs.isEmpty()) runs.append(", ");
            runs.append(feature.id());
         }
         source.sendSuccess(() -> Component.translatable("command.pulsenet.preset." + preset.id(), preset.id())
               .withStyle(preset == current ? ChatFormatting.GREEN : ChatFormatting.WHITE), false);
         if(!runs.isEmpty()){
            source.sendSuccess(() -> Component.literal("  " + runs).withStyle(ChatFormatting.GRAY), false);
         }
      }
      if(current == null){
         source.sendSuccess(() -> Component.translatable("command.pulsenet.preset.custom").withStyle(ChatFormatting.YELLOW), false);
      }else{
         source.sendSuccess(() -> Component.translatable("command.pulsenet.preset.current", current.id()).withStyle(ChatFormatting.GREEN), false);
      }
      return 1;
   }
   
   public static int loadPreset(CommandContext<CommandSourceStack> ctx, Preset preset){
      CommandSourceStack source = ctx.getSource();
      List<PulseConfig.PresetChange> changes = PulseConfig.load(preset);
      if(changes.isEmpty()){
         source.sendSuccess(() -> Component.translatable("command.pulsenet.preset.unchanged", preset.id()).withStyle(ChatFormatting.GREEN), false);
         return 1;
      }
      source.sendSuccess(() -> Component.translatable("command.pulsenet.preset.loaded", preset.id(), changes.size()).withStyle(ChatFormatting.GREEN), true);
      boolean atNextStart = false;
      for(PulseConfig.PresetChange change : changes){
         source.sendSuccess(() -> Component.translatable("command.pulsenet.preset.change", change.feature().id(),
               change.before().getSerializedName(), change.after().getSerializedName()).withStyle(ChatFormatting.GRAY), false);
         atNextStart |= change.feature() == Features.NETWORK_THREAD_PER_PLAYER;
      }
      if(atNextStart){
         source.sendSuccess(() -> Component.translatable("command.pulsenet.preset.restart", Features.NETWORK_THREAD_PER_PLAYER.id()).withStyle(ChatFormatting.YELLOW), false);
      }
      return changes.size();
   }
   
   public static int startBench(CommandContext<CommandSourceStack> ctx, Scenario scenario, int amount, boolean crowd){
      CommandSourceStack source = ctx.getSource();
      ServerPlayer subject = source.getPlayer();
      if(subject == null && !source.getServer().getPlayerList().getPlayers().isEmpty()){
         subject = source.getServer().getPlayerList().getPlayers().getFirst();
      }
      if(subject == null){
         source.sendFailure(Component.translatable("command.pulsenet.bench.no_player"));
         return 0;
      }
      Component problem = BenchRunner.start(source.getServer(), subject, scenario, amount, crowd, message -> source.sendSuccess(() -> message, false));
      if(problem != null){
         source.sendFailure(problem);
         return 0;
      }
      return 1;
   }
   
   public static int stopBench(CommandContext<CommandSourceStack> ctx){
      if(!BenchRunner.stop()){
         ctx.getSource().sendFailure(Component.translatable("command.pulsenet.bench.not_running"));
         return 0;
      }
      return 1;
   }
   
   public static int getVersion(CommandContext<CommandSourceStack> ctx){
      ctx.getSource().sendSuccess(() -> Component.literal("PulseNet " + FabricLoader.getInstance().getModContainer(PulseNet.MOD_ID).get().getMetadata().getVersion().getFriendlyString()), false);
      return 1;
   }
   
   public static int listClients(CommandContext<CommandSourceStack> ctx){
      MinecraftServer server = ctx.getSource().getServer();
      List<ServerPlayer> withPulseNet = PulseProtocol.playersWithPulseNet(server);
      ctx.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.clients", withPulseNet.size(), server.getPlayerList().getPlayerCount()).withStyle(ChatFormatting.GOLD), false);
      if(!withPulseNet.isEmpty()){
         String names = withPulseNet.stream().map(ServerPlayer::getPlainTextName).sorted().collect(Collectors.joining(", "));
         ctx.getSource().sendSuccess(() -> Component.literal(names).withStyle(ChatFormatting.GRAY), false);
      }
      return withPulseNet.size();
   }
   
   public static int openGui(CommandContext<CommandSourceStack> ctx){
      ServerPlayer player = ctx.getSource().getPlayer();
      if(player == null){
         ctx.getSource().sendFailure(Component.translatable("command.pulsenet.gui.no_player"));
         return 0;
      }
      new PulseConfigGui(player).open();
      return 1;
   }
   
   public static int reloadConfig(CommandContext<CommandSourceStack> ctx){
      // Reading sets every value again, which brings each feature up to date
      CONFIG.read();
      CONFIG.save();
      ctx.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.reload.success").withStyle(ChatFormatting.GREEN), true);
      return 1;
   }
   
   public static int listFeatures(CommandContext<CommandSourceStack> ctx){
      List<Feature> features = Features.all();
      ctx.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.features.header").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
      if(features.isEmpty()){
         ctx.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.features.none").withStyle(ChatFormatting.GRAY), false);
      }
      for(Feature feature : features){
         Feature.State state = feature.state();
         String setting = feature.mode().getSerializedName();
         Component tier = Component.literal(" [" + Preset.of(feature).id() + "]").withStyle(ChatFormatting.DARK_GRAY);
         if(state.givesWayTo() != null){
            ctx.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.features.gives_way", feature.id(), state.givesWayTo()).withStyle(ChatFormatting.YELLOW).append(tier), false);
         }else if(state.needs() != null){
            ctx.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.features.needs", feature.id(), state.needs()).withStyle(ChatFormatting.YELLOW).append(tier), false);
         }else if(state.active()){
            ctx.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.features.on", feature.id(), setting).withStyle(ChatFormatting.GREEN).append(tier), false);
         }else{
            ctx.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.features.off", feature.id(), setting).withStyle(ChatFormatting.GRAY).append(tier), false);
         }
      }
      return features.size();
   }
   
   // ========== Probe Commands ==========
   public static int sendProbeOverview(CommandContext<CommandSourceStack> ctx){
      ProbeSnapshot snapshot = PacketProbe.snapshot();
      ctx.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.header").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
      sendProbeReport(ctx, snapshot);
      return 1;
   }
   
   public static int sendProbeSizing(CommandContext<CommandSourceStack> ctx){
      CommandSourceStack source = ctx.getSource();
      ProbeSnapshot snapshot = serverSnapshot(source.getServer());
      String window = decimal(snapshot.elapsedSeconds());
      source.sendSuccess(() -> Component.translatable("command.pulsenet.probe.header_sizing").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
      source.sendSuccess(() -> Component.translatable("command.pulsenet.probe.window", window, snapshot.connections()).withStyle(ChatFormatting.GRAY), false);
      source.sendSuccess(() -> Component.translatable("command.pulsenet.probe.sizing.sends",
            snapshot.immediateSends(), snapshot.offThreadSends(), snapshot.packets()).withStyle(ChatFormatting.WHITE), false);
      source.sendSuccess(() -> Component.translatable("command.pulsenet.probe.sizing.small",
            snapshot.smallPackets(), kilobytes(snapshot.smallBytes()), kilobytes(snapshot.encodedBytes())).withStyle(ChatFormatting.WHITE), false);
      source.sendSuccess(() -> Component.translatable("command.pulsenet.probe.sizing.bundles",
            snapshot.bundlesSent(), snapshot.bundlesAfterBundle(), snapshot.bundleSubPackets()).withStyle(ChatFormatting.AQUA), false);
      source.sendSuccess(() -> Component.translatable("command.pulsenet.probe.sizing.chunk_window",
            snapshot.batchWindowOtherPackets(), kilobytes(snapshot.batchWindowOtherBytes()), kilobytes(snapshot.batchWindowChunkBytes())).withStyle(ChatFormatting.AQUA), false);
      source.sendSuccess(() -> Component.translatable("command.pulsenet.probe.sizing.entities",
            snapshot.entityRepeats(), snapshot.entityUpdates()).withStyle(ChatFormatting.AQUA), false);
      source.sendSuccess(() -> Component.translatable("command.pulsenet.probe.sizing.backlog",
            snapshot.backlogNonZero(), snapshot.backlogSamples(), kilobytes(snapshot.backlogMaxBytes())).withStyle(ChatFormatting.YELLOW), false);
      source.sendSuccess(() -> Component.translatable("command.pulsenet.probe.sizing.particles",
            snapshot.particlePackets(), kilobytes(snapshot.particleBytes()), snapshot.particlesInRuns()).withStyle(ChatFormatting.GREEN), false);
      source.sendSuccess(() -> Component.literal("  " + snapshot.particleRunHistogram()).withStyle(ChatFormatting.GRAY), false);
      ParticleStats.Totals gate = ParticleStats.snapshot();
      source.sendSuccess(() -> Component.translatable("command.pulsenet.probe.sizing.particle_gate",
            gate.droppedForSetting(), gate.rewrittenForSetting(), gate.particlesSpared(), gate.shedForBacklog()).withStyle(ChatFormatting.GREEN), false);
      source.sendSuccess(() -> Component.translatable("command.pulsenet.probe.sizing.particle_runs",
            gate.runsSent(), gate.packetsInRuns()).withStyle(ChatFormatting.GREEN), false);
      ContainerStats.Totals containers = ContainerStats.snapshot();
      source.sendSuccess(() -> Component.translatable("command.pulsenet.probe.sizing.containers",
            containers.containers(), containers.packets(), kilobytes(containers.bytes())).withStyle(ChatFormatting.GREEN), false);
      source.sendSuccess(() -> Component.translatable("command.pulsenet.probe.sizing.network_threads",
            NetworkThreads.threadsInUse(), NetworkThreads.mostOnOneThread(), NetworkThreads.made()).withStyle(ChatFormatting.YELLOW), false);
      MobVelocityStats.Totals velocity = MobVelocityStats.snapshot();
      source.sendSuccess(() -> Component.translatable("command.pulsenet.probe.sizing.mob_velocity",
            velocity.wanted(), velocity.heldBack(), velocity.forced()).withStyle(ChatFormatting.GREEN), false);
      source.sendSuccess(() -> Component.translatable("command.pulsenet.probe.sizing.mob_pushes", velocity.pushesPaced()).withStyle(ChatFormatting.GREEN), false);
      TickStats.Totals ticks = TickStats.snapshot();
      source.sendSuccess(() -> Component.translatable("command.pulsenet.probe.sizing.ticks",
            ticks.ticks(), decimal(ticks.averageMillis()), decimal(ticks.maxMillis()), decimal(ticks.packetPhaseAverageMillis())).withStyle(ChatFormatting.LIGHT_PURPLE), false);
      HoldStats.snapshot().forEach((id, totals) -> source.sendSuccess(() -> Component.translatable("command.pulsenet.probe.sizing.hold",
            id, totals.holds(), totals.flushes(), decimal(totals.averageMillis()), decimal(totals.maxMillis())).withStyle(ChatFormatting.LIGHT_PURPLE), false));
      snapshot.particleSettings().forEach((setting, totals) ->
            source.sendSuccess(() -> Component.translatable("command.pulsenet.probe.sizing.particle_setting",
                  setting, totals[0], totals[1], kilobytes(totals[2])).withStyle(ChatFormatting.GREEN), false));
      return 1;
   }
   
   private static ProbeSnapshot serverSnapshot(MinecraftServer server){
      return ProbeUtils.serverSnapshot(server);
   }
   
   private static ConnectionProbe probeOf(ServerPlayer player){
      return ProbeUtils.probeOf(player);
   }
   
   public static int sendProbePlayer(CommandContext<CommandSourceStack> ctx, ServerPlayer player){
      ConnectionProbe probe = probeOf(player);
      if(probe == null){
         ctx.getSource().sendFailure(Component.translatable("command.pulsenet.probe.not_probed", player.getName()));
         return 0;
      }
      int pending = ((PlayerChunkSenderAccessor) player.connection.chunkSender).pulsenet$getPendingChunks().size();
      ctx.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.header_player", player.getName()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
      sendProbeReport(ctx, PacketProbe.snapshot(probe));
      ctx.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.chunks_pending", pending).withStyle(ChatFormatting.WHITE), false);
      
      CommandSourceStack source = ctx.getSource();
      boolean asked = ClientReports.request(player, clientSnapshot -> {
         source.sendSuccess(() -> Component.translatable("command.pulsenet.probe.header_client", player.getName()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
         for(Component line : ProbeUtils.clientLines(clientSnapshot)){
            source.sendSuccess(() -> line, false);
         }
      });
      if(!asked){
         source.sendSuccess(() -> Component.translatable("command.pulsenet.probe.client.vanilla", player.getName()).withStyle(ChatFormatting.GRAY), false);
      }
      return 1;
   }
   
   private static void sendProbeReport(CommandContext<CommandSourceStack> ctx, ProbeSnapshot snapshot){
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
      
      ctx.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.window", window, snapshot.connections()).withStyle(ChatFormatting.GRAY), false);
      ctx.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.packets", packets, encoded).withStyle(ChatFormatting.WHITE), false);
      ctx.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.wire", wire).withStyle(ChatFormatting.WHITE), false);
      ctx.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.flushes", flushes, dataFlushes, perFlush).withStyle(ChatFormatting.AQUA), false);
      ctx.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.tasks", tasks).withStyle(ChatFormatting.AQUA), false);
      ctx.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.wait", waitAverage, waitMax).withStyle(ChatFormatting.YELLOW), false);
      ctx.getSource().sendSuccess(() -> Component.literal("  " + histogram).withStyle(ChatFormatting.GRAY), false);
      ctx.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.chunks", chunks, chunkRate).withStyle(ChatFormatting.GREEN), false);
      if(snapshot.chunkAcks() > 0){
         ctx.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.chunks_desired", lastDesired, minDesired, snapshot.chunkAcks()).withStyle(ChatFormatting.GREEN), false);
      }
   }
   
   public static int sendProbeTop(CommandContext<CommandSourceStack> ctx, boolean sortByBytes){
      ProbeSnapshot snapshot = PacketProbe.snapshot();
      List<ProbeSnapshot.PacketTypeTotals> types = snapshot.packetTypes(sortByBytes);
      ctx.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.header_top").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
      for(ProbeSnapshot.PacketTypeTotals type : types.subList(0, Math.min(PROBE_TOP_ROWS, types.size()))){
         String count = decimal(snapshot.perSecond(type.count()));
         String kilobytes = decimal(snapshot.perSecond(type.bytes()) / 1024.0);
         ctx.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.top_row", type.name(), count, kilobytes).withStyle(ChatFormatting.WHITE), false);
      }
      return 1;
   }
   
   public static int sendProbeSources(CommandContext<CommandSourceStack> ctx){
      CommandSourceStack source = ctx.getSource();
      if(!PacketSources.isEnabled()){
         source.sendFailure(Component.translatable("command.pulsenet.probe.sources.off"));
         return 0;
      }
      ProbeSnapshot snapshot = PacketProbe.snapshot();
      PacketSources.Totals totals = PacketSources.snapshot();
      source.sendSuccess(() -> Component.translatable("command.pulsenet.probe.header_sources").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
      source.sendSuccess(() -> Component.translatable("command.pulsenet.probe.sources.window",
            decimal(snapshot.elapsedSeconds()), totals.sendsSeen(), totals.samples()).withStyle(ChatFormatting.GRAY), false);
      sendSourceEntries(source, snapshot, SourceReport.byChain(totals, snapshot));
      return 1;
   }
   
   public static int sendProbeSourceClasses(CommandContext<CommandSourceStack> ctx, String mod){
      CommandSourceStack source = ctx.getSource();
      if(!PacketSources.isEnabled()){
         source.sendFailure(Component.translatable("command.pulsenet.probe.sources.off"));
         return 0;
      }
      ProbeSnapshot snapshot = PacketProbe.snapshot();
      List<SourceReport.Entry> entries = SourceReport.byClass(PacketSources.snapshot(), snapshot, mod);
      if(entries.isEmpty()){
         source.sendFailure(Component.translatable("command.pulsenet.probe.sources.no_mod", mod));
         return 0;
      }
      source.sendSuccess(() -> Component.translatable("command.pulsenet.probe.header_source_classes", mod).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
      sendSourceEntries(source, snapshot, entries);
      return 1;
   }
   
   private static void sendSourceEntries(CommandSourceStack source, ProbeSnapshot snapshot, List<SourceReport.Entry> entries){
      for(SourceReport.Entry entry : entries.subList(0, Math.min(PROBE_SOURCE_ROWS, entries.size()))){
         source.sendSuccess(() -> Component.translatable("command.pulsenet.probe.sources.row", entry.name(),
               decimal(snapshot.perSecond(entry.packets())), decimal(snapshot.perSecond(entry.estimatedBytes()) / 1024.0)).withStyle(ChatFormatting.WHITE), false);
         StringBuilder types = new StringBuilder();
         for(SourceReport.TypeShare type : entry.types().subList(0, Math.min(3, entry.types().size()))){
            if(!types.isEmpty()) types.append(", ");
            types.append(type.type()).append(" ").append(decimal(snapshot.perSecond(type.packets()))).append("/s");
         }
         source.sendSuccess(() -> Component.literal("  " + types).withStyle(ChatFormatting.GRAY), false);
      }
   }
   
   public static CompletableFuture<Suggestions> getSourceModSuggestions(SuggestionsBuilder builder){
      for(String mod : SourceReport.mods(PacketSources.snapshot())){
         if(mod.startsWith(builder.getRemaining())) builder.suggest(mod);
      }
      return builder.buildFuture();
   }
   
   public static int resetProbe(CommandContext<CommandSourceStack> ctx){
      PacketProbe.reset();
      int clients = ClientReports.resetAll(ctx.getSource().getServer());
      ctx.getSource().sendSuccess(() -> Component.translatable("command.pulsenet.probe.reset", clients).withStyle(ChatFormatting.GREEN), true);
      return 1;
   }
   
   public static int dumpProbe(CommandContext<CommandSourceStack> ctx, String label){
      CommandSourceStack source = ctx.getSource();
      int asked = ProbeUtils.write(source.getServer(), label, Map.of(),
            message -> source.sendSuccess(() -> message, false), source::sendFailure, () -> {
            });
      return asked < 0 ? 0 : 1;
   }
   
   private static String kilobytes(long bytes){
      return decimal(bytes / 1024.0);
   }
   
   private static String decimal(double value){
      return ProbeUtils.decimal(value);
   }
}

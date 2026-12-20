package net.borisshoes.pulsenet.callbacks;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.borisshoes.pulsenet.PulseNetCommands;
import net.borisshoes.pulsenet.bench.BenchRunner;
import net.borisshoes.pulsenet.bench.Scenario;
import net.borisshoes.pulsenet.feature.Preset;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.server.permissions.PermissionLevel;

import java.util.function.Predicate;

import static net.borisshoes.pulsenet.PulseNet.CONFIG;
import static net.borisshoes.pulsenet.PulseNet.DEV_MODE;
import static net.borisshoes.pulsenet.PulseNet.pulseId;
import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;
import static net.minecraft.commands.arguments.StringArgument.getString;
import static net.minecraft.commands.arguments.StringArgument.greedyString;
import static net.minecraft.commands.arguments.StringArgument.word;

public class CommandRegisterCallback {
   
   public static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext commandRegistryAccess, Commands.CommandSelection registrationEnvironment){
      registerCommands(dispatcher, DEV_MODE);
   }
   
   public static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher, boolean devMode){
      LiteralArgumentBuilder<CommandSourceStack> pulse = literal("pulse").requires(pulsePermission("pulse", PermissionLevel.ALL))
            .executes(PulseNetCommands::getVersion)
            .then(literal("reload").requires(pulsePermission("reload", PermissionLevel.GAMEMASTERS)).executes(PulseNetCommands::reloadConfig))
            .then(literal("features").requires(pulsePermission("features", PermissionLevel.GAMEMASTERS)).executes(PulseNetCommands::listFeatures))
            .then(literal("gui").requires(pulsePermission("gui", PermissionLevel.GAMEMASTERS)).executes(PulseNetCommands::openGui))
            .then(presetCommand())
            .then(literal("probe").requires(pulsePermission("probe", PermissionLevel.GAMEMASTERS))
                  .executes(PulseNetCommands::sendProbeOverview)
                  .then(literal("top")
                        .executes(ctx -> PulseNetCommands.sendProbeTop(ctx, true))
                        .then(literal("bytes").executes(ctx -> PulseNetCommands.sendProbeTop(ctx, true)))
                        .then(literal("count").executes(ctx -> PulseNetCommands.sendProbeTop(ctx, false))))
                  .then(literal("player")
                        .then(argument("player", EntityArgument.player())
                              .executes(ctx -> PulseNetCommands.sendProbePlayer(ctx, EntityArgument.getPlayer(ctx, "player")))))
                  .then(literal("sizing").executes(PulseNetCommands::sendProbeSizing))
                  .then(literal("sources")
                        .executes(PulseNetCommands::sendProbeSources)
                        .then(argument("mod", greedyString()).suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> PulseNetCommands.getSourceModSuggestions(builder)))
                              .executes(ctx -> PulseNetCommands.sendProbeSourceClasses(ctx, getString(ctx, "mod")))))
                  .then(literal("reset").executes(PulseNetCommands::resetProbe))
                  .then(literal("dump")
                        .executes(ctx -> PulseNetCommands.dumpProbe(ctx, "probe"))
                        .then(argument("label", word())
                              .executes(ctx -> PulseNetCommands.dumpProbe(ctx, getString(ctx, "label"))))));
      
      if(devMode){
         pulse.then(benchCommand());
      }
      
      dispatcher.register(pulse);
      dispatcher.register(CONFIG.generateCommand("pulse", "config"));
   }
   
   private static LiteralArgumentBuilder<CommandSourceStack> presetCommand(){
      LiteralArgumentBuilder<CommandSourceStack> command = literal("preset").requires(pulsePermission("preset", PermissionLevel.GAMEMASTERS))
            .executes(PulseNetCommands::listPresets);
      for(Preset preset : Preset.values()){
         command.then(literal(preset.id()).executes(ctx -> PulseNetCommands.loadPreset(ctx, preset)));
      }
      return command;
   }
   
   private static LiteralArgumentBuilder<CommandSourceStack> benchCommand(){
      LiteralArgumentBuilder<CommandSourceStack> bench = literal("bench").requires(pulsePermission("bench", PermissionLevel.GAMEMASTERS))
            .then(literal("stop").executes(PulseNetCommands::stopBench));
      for(Scenario scenario : BenchRunner.scenarios().values()){
         bench.then(literal(scenario.id())
               .executes(ctx -> PulseNetCommands.startBench(ctx, scenario, scenario.defaultAmount(), false))
               .then(literal("crowd").executes(ctx -> PulseNetCommands.startBench(ctx, scenario, scenario.defaultAmount(), true)))
               .then(argument("amount", IntegerArgument.integer(1, 100000))
                     .executes(ctx -> PulseNetCommands.startBench(ctx, scenario, IntegerArgument.getInteger(ctx, "amount"), false))
                     .then(literal("crowd").executes(ctx -> PulseNetCommands.startBench(ctx, scenario, IntegerArgument.getInteger(ctx, "amount"), true)))));
      }
      return bench;
   }
   
   private static Predicate<CommandSourceStack> pulsePermission(String permission, PermissionLevel level){
      return PermissionPredicates.require(pulseId(permission), level);
   }
}

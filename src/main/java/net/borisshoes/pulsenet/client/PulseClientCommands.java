package net.borisshoes.pulsenet.client;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.borisshoes.pulsenet.PulseNet;
import net.borisshoes.pulsenet.network.probe.ClientProbe;
import net.borisshoes.pulsenet.utils.ProbeUtils;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import static net.borisshoes.pulsenet.PulseNet.DEV_MODE;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

public class PulseClientCommands {
   
   public static void register(CommandDispatcher<FabricClientCommandSource> dispatcher, CommandBuildContext buildContext){
      LiteralArgumentBuilder<FabricClientCommandSource> pulseClient = literal("pulseclient")
            .then(literal("probe")
                  .executes(context -> show(context.getSource()))
                  .then(literal("reset")
                        .executes(context -> reset(context.getSource())))
                  .then(literal("dump")
                        .executes(context -> dump(context.getSource(), "probe"))
                        .then(argument("label", StringArgumentType.word())
                              .executes(context -> dump(context.getSource(), StringArgumentType.getString(context, "label"))))));
      
      if(DEV_MODE){
         pulseClient.then(literal("bench")
               .then(literal("allow")
                     .executes(context -> allowBench(context.getSource(), true)))
               .then(literal("deny")
                     .executes(context -> allowBench(context.getSource(), false))));
      }
      
      dispatcher.register(pulseClient);
   }
   
   private static int allowBench(FabricClientCommandSource source, boolean allow){
      BenchDriver.setAllowed(allow);
      source.sendFeedback(Component.translatable(allow ? "command.pulsenet.bench.client.allowed" : "command.pulsenet.bench.client.denied")
            .withStyle(allow ? ChatFormatting.YELLOW : ChatFormatting.GREEN));
      return 1;
   }
   
   private static int show(FabricClientCommandSource source){
      source.sendFeedback(Component.translatable("command.pulsenet.probe.header_own_client").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
      for(Component line : ProbeUtils.clientLines(ClientProbe.INSTANCE.snapshot())){
         source.sendFeedback(line);
      }
      return 1;
   }
   
   private static int reset(FabricClientCommandSource source){
      ClientProbe.INSTANCE.reset();
      source.sendFeedback(Component.translatable("command.pulsenet.probe.client.reset").withStyle(ChatFormatting.GREEN));
      return 1;
   }
   
   private static int dump(FabricClientCommandSource source, String label){
      String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
      Path path = FabricLoader.getInstance().getGameDir().resolve("pulsenet-probe").resolve(label + "-" + time + "-client.csv");
      try{
         ClientProbe.INSTANCE.snapshot().writeCsv(path, label, source.getPlayer().getPlainTextName());
      }catch(IOException e){
         PulseNet.log(2, "Failed to write client probe results: " + e);
         source.sendError(Component.translatable("command.pulsenet.probe.dump_failed", e.getMessage()));
         return 0;
      }
      source.sendFeedback(Component.translatable("command.pulsenet.probe.dumped", path.toString()).withStyle(ChatFormatting.GREEN));
      return 1;
   }
}

package net.borisshoes.pulsenet.bench.scenario;

import net.borisshoes.pulsenet.bench.BenchContext;
import net.borisshoes.pulsenet.bench.Scenario;
import net.borisshoes.pulsenet.network.protocol.BenchActionPayload;
import net.borisshoes.pulsenet.network.protocol.PulseProtocol;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class InteractScenario implements Scenario {
   
   private static final int HOTBAR_MENU_SLOT = 36;
   
   private IronGolem target;
   private BlockPos block;
   private ItemStack heldBefore = ItemStack.EMPTY;
   
   @Override
   public String id(){
      return "interact";
   }
   
   @Override
   public int defaultAmount(){
      return 200;
   }
   
   @Override
   public @Nullable Component setUp(BenchContext context){
      ServerPlayer player = context.player();
      if(!PulseProtocol.hasPulseNet(player)){
         return Component.translatable("command.pulsenet.bench.interact.needs_client", player.getName());
      }
      if(!PulseProtocol.allowsBench(player)){
         return Component.translatable("command.pulsenet.bench.interact.needs_consent", player.getName());
      }
      
      BlockPos site = BenchContext.SITE_A;
      context.buildPlatform(site, 4);
      context.placePlayer(site);
      
      target = EntityTypes.IRON_GOLEM.create(context.level(), EntitySpawnReason.COMMAND);
      if(target == null){
         return Component.translatable("command.pulsenet.bench.never_ready", id());
      }
      target.snapTo(Vec3.atBottomCenterOf(site.offset(0, 0, 2)), 180, 0);
      target.setNoAi(true);
      target.setPersistenceRequired();
      context.spawn(target);
      
      block = site.offset(1, 0, 1);
      context.setBlock(block, Blocks.STONE.defaultBlockState());
      
      heldBefore = player.getInventory().getItem(0).copy();
      player.getInventory().setItem(0, new ItemStack(Items.STICK));
      return null;
   }
   
   @Override
   public void start(BenchContext context){
      ServerPlayNetworking.send(context.player(), new BenchActionPayload(context.amount(), target.getId(), block, HOTBAR_MENU_SLOT));
   }
   
   @Override
   public void tick(BenchContext context, int tick){
      target.setHealth(target.getMaxHealth());
      if(context.level().getBlockState(block).isAir()){
         context.level().setBlockAndUpdate(block, Blocks.STONE.defaultBlockState());
      }
   }
   
   @Override
   public void tearDown(BenchContext context){
      ServerPlayer player = context.player();
      if(!player.hasDisconnected()){
         ServerPlayNetworking.send(player, new BenchActionPayload(0, 0, BlockPos.ZERO, 0));
         player.getInventory().setItem(0, heldBefore);
      }
      target = null;
   }
}

package net.borisshoes.pulsenet.bench;

import eu.pb4.polymer.virtualentity.api.ElementHolder;
import net.borisshoes.pulsenet.mixins.PlayerChunkSenderAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class BenchContext {
   
   public static final BlockPos SITE_A = new BlockPos(3000, 200, 3000);
   public static final BlockPos SITE_B = new BlockPos(4024, 200, 3000);
   
   private static final int QUIET_TICKS = 60;
   
   private final MinecraftServer server;
   private final ServerLevel level;
   private final ServerPlayer player;
   private final int amount;
   
   private final Map<BlockPos, BlockState> changedBlocks = new LinkedHashMap<>();
   private final List<Entity> entities = new ArrayList<>();
   private final List<ElementHolder> holders = new ArrayList<>();
   private final List<ChunkPos> forcedChunks = new ArrayList<>();
   private final Map<String, String> notes = new LinkedHashMap<>();
   
   private record Home(ServerPlayer player, ServerLevel level, Vec3 position, float yaw, float pitch, GameType gameMode) {
      static Home of(ServerPlayer player){
         return new Home(player, player.level(), player.position(), player.getYRot(), player.getXRot(), player.gameMode.getGameModeForPlayer());
      }
      
      void restore(){
         if(player.hasDisconnected()) return;
         player.teleportTo(level, position.x, position.y, position.z, Set.of(), yaw, pitch, false);
         player.setGameMode(gameMode);
      }
   }
   
   private static final double CROWD_SPACING = 1.5;
   
   private final Home home;
   private final List<Home> crowd = new ArrayList<>();
   
   private int quietTicks;
   private int quietCheckedTick = -1;
   
   BenchContext(MinecraftServer server, ServerPlayer player, int amount){
      this.server = server;
      this.level = server.overworld();
      this.player = player;
      this.amount = amount;
      this.home = Home.of(player);
   }
   
   public MinecraftServer server(){
      return server;
   }
   
   public ServerLevel level(){
      return level;
   }
   
   public ServerPlayer player(){
      return player;
   }
   
   public int amount(){
      return amount;
   }
   
   // ========== Building ==========
   public void setBlock(BlockPos pos, BlockState state){
      BlockPos key = pos.immutable();
      changedBlocks.putIfAbsent(key, level.getBlockState(key));
      level.setBlockAndUpdate(key, state);
   }
   
   public void buildPlatform(BlockPos feet, int radius){
      for(int x = -radius; x <= radius; x++){
         for(int z = -radius; z <= radius; z++){
            setBlock(feet.offset(x, -1, z), Blocks.BARRIER.defaultBlockState());
         }
      }
   }
   
   public <T extends Entity> T spawn(T entity){
      level.addFreshEntity(entity);
      entities.add(entity);
      return entity;
   }
   
   public <T extends ElementHolder> T track(T holder){
      holders.add(holder);
      return holder;
   }
   
   public void forceChunksAround(BlockPos center, int blockRadius){
      ChunkPos min = ChunkPos.containing(center.offset(-blockRadius, 0, -blockRadius));
      ChunkPos max = ChunkPos.containing(center.offset(blockRadius, 0, blockRadius));
      for(int x = min.x(); x <= max.x(); x++){
         for(int z = min.z(); z <= max.z(); z++){
            if(level.setChunkForced(x, z, true)){
               forcedChunks.add(new ChunkPos(x, z));
            }
         }
      }
   }
   
   // ========== The player ==========
   public void placePlayer(BlockPos feet){
      player.setGameMode(GameType.CREATIVE);
      player.teleportTo(level, feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, Set.of(), 0, 0, false);
      quietTicks = 0;
   }
   
   public int gatherCrowd(){
      BlockPos centre = player.blockPosition();
      List<ServerPlayer> others = new ArrayList<>(server.getPlayerList().getPlayers());
      others.remove(player);
      if(others.isEmpty()) return 0;
      
      int side = (int) Math.ceil(Math.sqrt(others.size() + 1));
      if(side % 2 == 0) side++;
      buildPlatform(centre, (int) Math.ceil(side * CROWD_SPACING / 2) + 1);
      int cell = 0;
      for(ServerPlayer other : others){
         if(cell == side * side / 2) cell++;
         double x = centre.getX() + 0.5 + (cell % side - side / 2) * CROWD_SPACING;
         double z = centre.getZ() + 0.5 + (cell / side - side / 2) * CROWD_SPACING;
         cell++;
         crowd.add(Home.of(other));
         other.setGameMode(GameType.CREATIVE);
         other.teleportTo(level, x, centre.getY(), z, Set.of(), 0, 0, false);
      }
      quietTicks = 0;
      return crowd.size();
   }
   
   public boolean chunksHaveArrived(){
      if(server.getTickCount() == quietCheckedTick) return quietTicks >= QUIET_TICKS;
      quietCheckedTick = server.getTickCount();
      boolean waiting = hasPendingChunks(player);
      for(Home member : crowd){
         waiting |= !member.player().hasDisconnected() && hasPendingChunks(member.player());
      }
      quietTicks = waiting ? 0 : quietTicks + 1;
      return quietTicks >= QUIET_TICKS;
   }
   
   private static boolean hasPendingChunks(ServerPlayer player){
      return !((PlayerChunkSenderAccessor) player.connection.chunkSender).pulsenet$getPendingChunks().isEmpty();
   }
   
   public static int quietTicks(){
      return QUIET_TICKS;
   }
   
   // ========== Results ==========
   public void note(String name, Object value){
      notes.put(name, String.valueOf(value));
   }
   
   Map<String, String> notes(){
      return notes;
   }
   
   // ========== Cleaning up ==========
   void restore(){
      holders.forEach(ElementHolder::destroy);
      entities.forEach(Entity::discard);
      List<Map.Entry<BlockPos, BlockState>> blocks = new ArrayList<>(changedBlocks.entrySet());
      for(int i = blocks.size() - 1; i >= 0; i--){
         level.setBlockAndUpdate(blocks.get(i).getKey(), blocks.get(i).getValue());
      }
      for(ChunkPos chunk : forcedChunks){
         level.setChunkForced(chunk.x(), chunk.z(), false);
      }
      crowd.forEach(Home::restore);
      home.restore();
   }
}

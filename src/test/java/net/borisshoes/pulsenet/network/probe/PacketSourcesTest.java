package net.borisshoes.pulsenet.network.probe;

import net.borisshoes.pulsenet.PulseNet;
import net.borisshoes.pulsenet.network.probe.PacketSources.Kind;
import net.borisshoes.pulsenet.network.probe.PacketSources.Source;
import net.borisshoes.pulsenet.network.probe.PacketSources.Step;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testmod.Sender;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PacketSourcesTest {
   
   private static final Step SEND_PATH = new Step(Kind.TRANSPARENT, null, null);
   private static final Step BRIDGE = new Step(Kind.BRIDGE, null, null);
   private static final Step ROOT = new Step(Kind.VANILLA_ROOT, null, "MinecraftServer");
   
   @BeforeAll
   static void bootstrap(){
      SharedConstants.tryDetectVersion();
      Bootstrap.bootStrap();
   }
   
   @BeforeEach
   void setUp(){
      PacketSources.setLookup(path -> path.startsWith("testmod/") ? "testmod" : PulseNet.modOfClassFile(path));
      PacketSources.setSamplesPerSecond(PacketSources.DEFAULT_SAMPLES_PER_SECOND);
      PacketSources.reset();
      PacketSources.resetPace();
   }
   
   @AfterEach
   void tearDown(){
      PacketSources.setEnabled(false);
      PacketSources.reset();
   }
   
   private static Step vanilla(String label){
      return new Step(Kind.VANILLA, null, label);
   }
   
   private static Step mod(String id, String label){
      return new Step(Kind.MOD, id, label);
   }
   
   private static Step mixin(String id, String label){
      return new Step(Kind.MIXIN, id, label);
   }
   
   private static Source trace(Step... innermostFirst){
      return PacketSources.trace(List.of(innermostFirst).iterator());
   }
   
   // ─── Reading a stack ────────────────────────────────────────────────
   
   @Test
   void vanillaAloneIsNamedByTheClassThatSent(){
      Source source = trace(SEND_PATH, SEND_PATH, vanilla("ServerEntity"), vanilla("ChunkMap"), vanilla("ServerLevel"), ROOT, mod("outside", "Launcher"));
      assertEquals("minecraft:ServerEntity", source.chain());
      assertEquals("", source.detail());
   }
   
   @Test
   void modsAreListedOutermostFirstAndTheVanillaSenderLast(){
      Source source = trace(SEND_PATH, vanilla("ServerLevel"), mod("borislib", "ParticleEffectUtils"), mod("arcananovum", "ArcanaEffectUtils"),
            mod("arcananovum", "DragonBossFight"), mod("arcananovum", "ArcanaNovum"), mod("arcananovum", "TickTimers"), vanilla("ServerLevel"), ROOT);
      assertEquals("arcananovum > borislib > minecraft:ServerLevel", source.chain());
      assertEquals("ArcanaNovum > DragonBossFight > ArcanaEffectUtils", source.detail(), "the three classes nearest the send, outermost first");
   }
   
   @Test
   void aModThatSendsItselfHasNoVanillaClassAfterIt(){
      Source source = trace(SEND_PATH, mod("polymer-virtual-entity", "ElementHolder"), mixin("polymer-virtual-entity", "ServerWorldMixin"), vanilla("ServerLevel"), ROOT);
      assertEquals("polymer-virtual-entity", source.chain());
      assertEquals("ServerWorldMixin > ElementHolder", source.detail());
   }
   
   @Test
   void aMixinThatWrapsAVanillaCallIsNotTheSender(){
      Source source = trace(SEND_PATH, vanilla("ServerEntity"), vanilla("ServerLevel"), BRIDGE, SEND_PATH, mixin("profiler", "ServerLevelMixin"), vanilla("ServerLevel"), ROOT);
      assertEquals("minecraft:ServerEntity", source.chain());
   }
   
   @Test
   void aMixinThatCallsVanillaDirectlyIsTheSender(){
      Source source = trace(SEND_PATH, vanilla("ServerLevel"), mixin("effects", "PlayerMixin"), vanilla("ServerPlayer"), ROOT);
      assertEquals("effects > minecraft:ServerLevel", source.chain());
   }
   
   @Test
   void aModSeenTwiceIsListedOnceWhereItIsNearestTheSend(){
      // A library that both runs the game's timer and sends for it: the game is what started this
      Source source = trace(SEND_PATH, mod("lib", "Net"), mod("game", "Arena"), mod("lib", "Scheduler"), ROOT);
      assertEquals("game > lib", source.chain());
      assertEquals("Arena", source.detail());
   }
   
   @Test
   void aMethodThatWasHandedThePacketIsNotItsSender(){
      // Polymer stands between the tracker and the connection for every entity packet
      Source relayed = trace(SEND_PATH, vanilla("ChunkMap").asRelay(), mod("polymer-core", "PolymerServerEntitySynchronizer").asRelay(),
            vanilla("ServerEntity"), vanilla("ChunkMap"), ROOT);
      assertEquals("minecraft:ServerEntity", relayed.chain());
      
      // A mod's own send helper is skipped too, and the class that called it is what shows
      Source helper = trace(SEND_PATH, mod("game", "Network").asRelay(), mod("game", "Arena"), ROOT);
      assertEquals("game", helper.chain());
      assertEquals("Arena", helper.detail());
   }
   
   @Test
   void aPacketOnlyEverPassedAlongIsNamedByWhoPassedItFirst(){
      assertEquals("minecraft:PlayerList", trace(SEND_PATH, vanilla("PlayerList").asRelay(), ROOT).chain());
   }
   
   @Test
   void nothingRecognisableIsUnknown(){
      assertEquals("unknown", trace(SEND_PATH, SEND_PATH).chain());
   }
   
   // ─── What real classes count as ─────────────────────────────────────
   
   private static String methodEndingIn(Class<?> type, String ending){
      for(Method method : type.getDeclaredMethods()){
         if(method.getName().endsWith(ending)) return method.getName();
      }
      throw new AssertionError("no method ending in " + ending + " in " + type);
   }
   
   @Test
   void vanillaClassesAreNamedAndTheTickLoopEndsTheSearch(){
      assertEquals(vanilla("ServerEntity"), PacketSources.describe(ServerEntity.class, "sendChanges"));
      assertEquals(Kind.VANILLA_ROOT, PacketSources.describe(MinecraftServer.class, "tickServer").kind());
      assertEquals(vanilla("ServerGamePacketListenerImpl"), PacketSources.describe(ServerGamePacketListenerImpl.class, "handleMovePlayer"));
   }
   
   @Test
   void theSendPathItselfIsSkipped(){
      assertEquals(Kind.TRANSPARENT, PacketSources.describe(ServerCommonPacketListenerImpl.class, "send").kind());
      assertEquals(Kind.TRANSPARENT, PacketSources.describe(net.minecraft.network.Connection.class, "send").kind());
      assertEquals(Kind.TRANSPARENT, PacketSources.describe(PacketSources.class, "onSend").kind());
      assertEquals(Kind.TRANSPARENT, PacketSources.describe(io.netty.channel.Channel.class, "write").kind());
   }
   
   @Test
   void mixinMethodsBelongToTheModThatOwnsTheMixin(){
      Step polymer = PacketSources.describe(ServerLevel.class, methodEndingIn(ServerLevel.class, "$tickHolders"));
      assertEquals(Kind.MIXIN, polymer.kind());
      assertEquals("polymer-virtual-entity", polymer.owner());
      
      // PulseNet's own hooks and Fabric API's event hooks are how things get called, not who sends
      assertEquals(Kind.TRANSPARENT, PacketSources.describe(ServerCommonPacketListenerImpl.class, methodEndingIn(ServerCommonPacketListenerImpl.class, "$onSend")).kind());
      assertEquals(Kind.TRANSPARENT, PacketSources.describe(MinecraftServer.class, methodEndingIn(MinecraftServer.class, "$onEndTick")).kind());
      assertEquals(Kind.BRIDGE, PacketSources.describe(ServerCommonPacketListenerImpl.class, methodEndingIn(ServerCommonPacketListenerImpl.class, "$bridge$send$" + bridgeNumber())).kind());
   }
   
   private static String bridgeNumber(){
      for(Method method : ServerCommonPacketListenerImpl.class.getDeclaredMethods()){
         if(method.getName().startsWith("mixinextras$bridge$send$"))
            return method.getName().substring("mixinextras$bridge$send$".length());
      }
      throw new AssertionError("no bridge method");
   }
   
   // ─── Counting ───────────────────────────────────────────────────────
   
   @Test
   void aSendIsFiledUnderTheClassThatCalled(){
      Sender.closeContainer();
      PacketSources.Totals totals = PacketSources.snapshot();
      assertEquals(1, totals.sendsSeen());
      assertEquals(1, totals.rows().size());
      PacketSources.Row row = totals.rows().getFirst();
      assertEquals("testmod", row.chain());
      assertEquals("Sender", row.detail());
      assertEquals("ClientboundContainerClosePacket", row.type());
      assertEquals(1, row.packets());
   }
   
   @Test
   void aBundleCountsAsThePacketsInside(){
      Sender.bundle();
      long close = 0;
      long total = 0;
      for(PacketSources.Row row : PacketSources.snapshot().rows()){
         total += row.packets();
         if(row.type().equals("ClientboundContainerClosePacket")) close += row.packets();
      }
      assertEquals(2, close);
      assertEquals(3, total);
   }
   
   @Test
   void manySendsAreSampledAndStillAddUp(){
      PacketSources.setSamplesPerSecond(50);
      int sends = 400_000;
      long start = System.nanoTime();
      Sender.closeContainers(sends);
      double micros = (System.nanoTime() - start) / 1000.0;
      
      PacketSources.Totals totals = PacketSources.snapshot();
      long counted = totals.rows().stream().mapToLong(PacketSources.Row::packets).sum();
      System.out.println("SOURCES " + sends + " sends, " + totals.samples() + " stacks read, counted " + counted + ", " + String.format("%.3f", micros / sends) + " us a send");
      assertEquals(counted, totals.sendsSeen());
      assertTrue(totals.samples() < sends / 20, totals.samples() + " stacks were read");
      assertTrue(Math.abs(counted - sends) < sends * 0.02, "counted " + counted);
   }
   
   @Test
   void stackReadsAreCheapEnoughToLeaveOn(){
      PacketSources.setSamplesPerSecond(100000);
      Sender.closeContainers(20_000);
      long best = Long.MAX_VALUE;
      for(int round = 0; round < 5; round++){
         PacketSources.reset();
         PacketSources.resetPace();
         long start = System.nanoTime();
         Sender.closeContainers(5_000);
         long samples = PacketSources.snapshot().samples();
         if(samples > 0) best = Math.min(best, (System.nanoTime() - start) / samples);
      }
      System.out.println("SOURCES one stack read: " + best + " ns");
      assertTrue(best < 200_000, best + " ns");
   }
}

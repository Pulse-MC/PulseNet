package net.borisshoes.pulsenet;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Loads each class PulseNet mixes into and checks that something of ours ended up in it. Most of
 * the probe's hooks are optional so that a vanilla change cannot stop the game from starting, which
 * also means a hook that no longer matches would otherwise go missing without a word.
 */
class MixinApplicationTest {
   
   private static void assertMixedIn(String className) throws ClassNotFoundException{
      // Loading without initialising is enough to run the class through Mixin
      Class<?> target = Class.forName(className, false, MixinApplicationTest.class.getClassLoader());
      boolean found = Arrays.stream(target.getDeclaredMethods()).map(Method::getName).anyMatch(name -> name.contains("pulsenet$"));
      assertTrue(found, "nothing from PulseNet was mixed into " + className);
   }
   
   @TestFactory
   Stream<DynamicTest> commonMixinsApply(){
      return Stream.of(
            "net.minecraft.network.Connection",
            "net.minecraft.network.PacketEncoder",
            "net.minecraft.network.PacketDecoder",
            "net.minecraft.network.PacketProcessor",
            "net.minecraft.server.MinecraftServer",
            "net.minecraft.server.level.ServerEntity",
            "net.minecraft.world.entity.Entity",
            "net.minecraft.server.network.EventLoopGroupHolder",
            "net.minecraft.server.network.PlayerChunkSender",
            "net.minecraft.server.network.ServerCommonPacketListenerImpl",
            "net.minecraft.server.network.ServerGamePacketListenerImpl"
      ).map(className -> DynamicTest.dynamicTest(className, () -> assertMixedIn(className)));
   }
   
   @TestFactory
   Stream<DynamicTest> clientMixinsApply(){
      Assumptions.assumeTrue(FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT, "client mixins only apply on a client");
      return Stream.of(
            "net.minecraft.client.Minecraft",
            "net.minecraft.client.multiplayer.ChunkBatchSizeCalculator",
            "net.minecraft.client.particle.ParticleEngine",
            "net.minecraft.network.PacketProcessor"
      ).map(className -> DynamicTest.dynamicTest(className, () -> assertMixedIn(className)));
   }
}

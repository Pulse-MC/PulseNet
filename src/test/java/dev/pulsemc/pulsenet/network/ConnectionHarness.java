package dev.pulsemc.pulsenet.network;

import dev.pulsemc.pulsenet.PulseNet;
import dev.pulsemc.pulsenet.config.ConfigManager;
import dev.pulsemc.pulsenet.config.ConfigValue;
import dev.pulsemc.pulsenet.config.IConfigSetting;
import dev.pulsemc.pulsenet.network.probe.ConnectionProbe;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import io.netty.channel.DefaultEventLoopGroup;
import io.netty.channel.local.LocalChannel;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import sun.misc.Unsafe;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;

/**
 * Runs the real send path (listener, PacketBuffer, Connection and all the mixins) over a channel
 * with its own event loop thread, so server thread and event loop ordering behaves as it does in
 * a real server. The calling thread plays the server thread.
 * <p>
 * Booting a server and a player is out of scope for these tests, so the server and listener are
 * allocated without running their constructors and only the fields the send path reads are set.
 */
final class ConnectionHarness implements AutoCloseable {

   private static final String CONFIG_FILE = "pulse.properties";
   private static final Unsafe UNSAFE = loadUnsafe();

   private final DefaultEventLoopGroup group = new DefaultEventLoopGroup(1);
   private final LocalChannel channel = new LocalChannel();
   private final Capture capture = new Capture();

   final Connection connection = new Connection(PacketFlow.SERVERBOUND);
   final ServerGamePacketListenerImpl listener;
   final PacketBuffer buffer;

   ConnectionHarness() throws Exception{
      bootstrap();
      group.register(channel).sync();
      group.submit(() -> {
         channel.pipeline().addLast("packet_handler", connection);
         channel.pipeline().fireChannelActive();
         channel.pipeline().addFirst("capture", capture);
      }).get();

      MinecraftServer server = allocate(DedicatedServer.class);
      setField(MinecraftServer.class, server, "serverThread", Thread.currentThread());

      listener = allocate(ServerGamePacketListenerImpl.class);
      setField(ServerCommonPacketListenerImpl.class, listener, "server", server);
      setField(ServerCommonPacketListenerImpl.class, listener, "connection", connection);
      setField(Connection.class, connection, "packetListener", listener);

      buffer = new PacketBuffer(listener, connection, server);
      for(Field field : ServerCommonPacketListenerImpl.class.getDeclaredFields()){
         if(field.getType() == PacketBuffer.class){
            field.setAccessible(true);
            field.set(listener, buffer);
         }
      }
   }

   /** Waits for everything already handed to the event loop to finish. */
   void sync() throws ExecutionException, InterruptedException{
      channel.eventLoop().submit(() -> {}).get();
   }

   /** The packets of each flush that carried data, in the order they were flushed. */
   List<List<Packet<?>>> flushes() throws ExecutionException, InterruptedException{
      sync();
      return List.copyOf(capture.flushes);
   }

   /** Every flushed packet in wire order. */
   List<Packet<?>> flushedPackets() throws ExecutionException, InterruptedException{
      return flushes().stream().<Packet<?>>flatMap(List::stream).toList();
   }

   /** Packets written to the channel that no flush has sent yet. */
   List<Packet<?>> unflushedPackets() throws ExecutionException, InterruptedException{
      sync();
      return List.copyOf(capture.pending);
   }

   ConnectionProbe probe(){
      return ((ConnectionAccess) connection).pulsenet$getProbe();
   }

   @Override
   public void close(){
      buffer.cleanup();
      group.shutdownGracefully();
   }

   // ─── Config ─────────────────────────────────────────────────────────

   @SuppressWarnings("unchecked")
   static void setConfig(IConfigSetting<?> setting, Object value){
      for(ConfigValue configValue : PulseNet.CONFIG.values){
         if(configValue.getName().equals(setting.getName())){
            configValue.setValue(value);
         }
      }
      PacketBuffer.reload();
   }

   /** Puts every setting back to its default, ignoring any file left by an earlier run. */
   static void resetConfig() throws IOException{
      bootstrap();
      Files.deleteIfExists(FabricLoader.getInstance().getConfigDir().resolve(CONFIG_FILE));
      PulseNet.CONFIG.read();
      PacketBuffer.reload();
   }
   
   private static synchronized void bootstrap(){
      if(PulseNet.CONFIG != null) return;
      SharedConstants.tryDetectVersion();
      Bootstrap.bootStrap();
      PulseNet.CONFIG = new ConfigManager(PulseNet.MOD_ID, "pulsenet", CONFIG_FILE, PulseNet.CONFIG_SETTINGS);
   }

   // ─── Reflection helpers ─────────────────────────────────────────────

   @SuppressWarnings("unchecked")
   static <T> T allocate(Class<T> type){
      try{
         return (T) UNSAFE.allocateInstance(type);
      }catch(InstantiationException e){
         throw new IllegalStateException(e);
      }
   }

   private static void setField(Class<?> owner, Object target, String name, Object value) throws ReflectiveOperationException{
      Field field = owner.getDeclaredField(name);
      field.setAccessible(true);
      field.set(target, value);
   }

   private static Unsafe loadUnsafe(){
      try{
         Field field = Unsafe.class.getDeclaredField("theUnsafe");
         field.setAccessible(true);
         return (Unsafe) field.get(null);
      }catch(ReflectiveOperationException e){
         throw new IllegalStateException(e);
      }
   }

   /** Stands in for the socket: records what is written and which flush sent it. */
   private static final class Capture extends ChannelDuplexHandler {
      final List<Packet<?>> pending = new CopyOnWriteArrayList<>();
      final List<List<Packet<?>>> flushes = new CopyOnWriteArrayList<>();

      @Override
      public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise){
         pending.add((Packet<?>) msg);
         promise.trySuccess();
      }

      @Override
      public void flush(ChannelHandlerContext ctx){
         if(pending.isEmpty()) return;
         flushes.add(new ArrayList<>(pending));
         pending.clear();
      }
   }
}

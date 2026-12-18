package dev.pulsemc.pulsenet.mixins;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pulsemc.pulsenet.network.ConnectionAccess;
import dev.pulsemc.pulsenet.network.ListenerAccess;
import dev.pulsemc.pulsenet.network.probe.ConnectionProbe;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class ServerCommonPacketListenerImplMixin implements ListenerAccess {

   @Shadow
   @Final
   protected Connection connection;

   @Override
   public Connection pulsenet$getConnection(){
      return this.connection;
   }

   /**
    * The one place PulseNet sees every packet a listener sends. It wraps the
    * {@code connection.send(packet, listener, flush)} call inside {@code send}, so it runs after the
    * mixins on {@code send} itself (Polymer's packet rewriting, for one) and gets the packet as it
    * will be written, together with vanilla's decision on whether to flush.
    * <p>
    * Anything that filters, holds or replaces packets belongs here, and must pass packets on through
    * {@code original} so that hooks further down still see each one.
    */
   @WrapOperation(
         method = "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;)V",
         at = @At(value = "INVOKE", target = "Lnet/minecraft/network/Connection;send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;Z)V"))
   private void pulsenet$onSend(Connection connection, Packet<?> packet, @Nullable ChannelFutureListener listener, boolean flush, Operation<Void> original){
      ConnectionProbe probe = ((ConnectionAccess) connection).pulsenet$getProbe();
      if(probe != null){
         probe.recordSent();
      }
      original.call(connection, packet, listener, flush);
   }
}

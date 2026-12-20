package net.borisshoes.pulsenet.mixins;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.netty.channel.IoHandlerFactory;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import net.borisshoes.pulsenet.network.NetworkThreads;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.network.EventLoopGroupHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.concurrent.ThreadFactory;

@Mixin(EventLoopGroupHolder.class)
public abstract class EventLoopGroupHolderMixin {
   
   // A client uses this holder too, and the in-memory one for singleplayer has no sockets to wait on
   @WrapOperation(method = "createEventLoopGroup",
         at = @At(value = "NEW", target = "(Ljava/util/concurrent/ThreadFactory;Lio/netty/channel/IoHandlerFactory;)Lio/netty/channel/MultiThreadIoEventLoopGroup;"),
         require = 0, expect = 1)
   private MultiThreadIoEventLoopGroup pulsenet$networkThreads(ThreadFactory threadFactory, IoHandlerFactory ioHandlerFactory, Operation<MultiThreadIoEventLoopGroup> original){
      if(FabricLoader.getInstance().getEnvironmentType() == EnvType.SERVER && (Object) this != EventLoopGroupHolder.local()){
         MultiThreadIoEventLoopGroup group = NetworkThreads.create(threadFactory, ioHandlerFactory);
         if(group != null) return group;
      }
      return original.call(threadFactory, ioHandlerFactory);
   }
}

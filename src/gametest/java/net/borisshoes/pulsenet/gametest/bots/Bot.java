package net.borisshoes.pulsenet.gametest.bots;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.CompressionDecoder;
import net.minecraft.network.CompressionEncoder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.VarInt;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketType;
import net.minecraft.network.protocol.common.ClientboundDisconnectPacket;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import net.minecraft.network.protocol.common.CommonPacketTypes;
import net.minecraft.network.protocol.common.ServerboundClientInformationPacket;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.network.protocol.common.ServerboundResourcePackPacket;
import net.minecraft.network.protocol.configuration.ClientboundSelectKnownPacks;
import net.minecraft.network.protocol.configuration.ConfigurationPacketTypes;
import net.minecraft.network.protocol.configuration.ConfigurationProtocols;
import net.minecraft.network.protocol.configuration.ServerboundAcceptCodeOfConductPacket;
import net.minecraft.network.protocol.configuration.ServerboundFinishConfigurationPacket;
import net.minecraft.network.protocol.configuration.ServerboundSelectKnownPacks;
import net.minecraft.network.protocol.cookie.ClientboundCookieRequestPacket;
import net.minecraft.network.protocol.cookie.CookiePacketTypes;
import net.minecraft.network.protocol.cookie.ServerboundCookieResponsePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.GamePacketTypes;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundChunkBatchReceivedPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.network.protocol.handshake.ClientIntent;
import net.minecraft.network.protocol.handshake.ClientIntentionPacket;
import net.minecraft.network.protocol.handshake.HandshakeProtocols;
import net.minecraft.network.protocol.login.ClientboundCustomQueryPacket;
import net.minecraft.network.protocol.login.ClientboundLoginDisconnectPacket;
import net.minecraft.network.protocol.login.ClientboundLoginFinishedPacket;
import net.minecraft.network.protocol.login.ClientboundSetupCompressionPacket;
import net.minecraft.network.protocol.login.ConnectionOptionsPacket;
import net.minecraft.network.protocol.login.LoginProtocols;
import net.minecraft.network.protocol.login.ServerboundCustomQueryAnswerPacket;
import net.minecraft.network.protocol.login.ServerboundHelloPacket;
import net.minecraft.network.protocol.login.ServerboundLoginAcknowledgedPacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * One fake player: the least a client has to do for the server to treat it as a real one.
 * <p>
 * It logs in, gets through configuration as a vanilla client would (it registers no channels, so
 * Fabric API and Polymer treat it as one), and then answers the few packets a server waits on:
 * keep-alives, pings, teleports and chunk batches. Everything else is read off the socket and thrown
 * away without being decoded, so a hundred of these cost the machine very little.
 * <p>
 * Packets are told apart by their network id, looked up from the game's own protocol tables, and
 * only the handful listed here are ever decoded. The play protocol's codecs want the server's
 * registries, which a bot never builds; none of the packets it sends or decodes uses them.
 */
final class Bot extends ChannelInboundHandlerAdapter {

   enum Phase { LOGIN, CONFIGURATION, PLAY, CLOSED }

   // A narrow view. A bot is there to be an audience, and every bench run moves the whole crowd to the test site and
   // back: with a full view that is hundreds of chunks for each bot each way, and minutes of compression a run
   static final int NARROW_VIEW = 3;
   // What the bot tells the server it can take, in chunks a tick. A real client measures this; 64 is near what one settles on
   private static final float CHUNKS_PER_TICK = 64f;

   private static final StreamCodec<ByteBuf, Packet<? super net.minecraft.network.protocol.handshake.ServerHandshakePacketListener>> HANDSHAKE_OUT = HandshakeProtocols.SERVERBOUND.codec();
   private static final StreamCodec<ByteBuf, Packet<? super net.minecraft.network.protocol.login.ServerLoginPacketListener>> LOGIN_OUT = LoginProtocols.SERVERBOUND.codec();
   private static final StreamCodec<ByteBuf, Packet<? super net.minecraft.network.protocol.login.ClientLoginPacketListener>> LOGIN_IN = LoginProtocols.CLIENTBOUND.codec();
   private static final StreamCodec<ByteBuf, Packet<? super net.minecraft.network.protocol.configuration.ServerConfigurationPacketListener>> CONFIGURATION_OUT = ConfigurationProtocols.SERVERBOUND.codec();
   private static final StreamCodec<ByteBuf, Packet<? super net.minecraft.network.protocol.game.ServerGamePacketListener>> PLAY_OUT = GameProtocols.SERVERBOUND_TEMPLATE
         .bind(RegistryFriendlyByteBuf.decorator(RegistryAccess.EMPTY), new GameProtocols.Context() {
            @Override
            public boolean hasInfiniteMaterials(){
               return false;
            }

            @Override
            public boolean canUseCommandBlocks(){
               return false;
            }
         }).codec();

   private static final Map<Integer, PacketType<?>> CONFIGURATION_IDS = ids(ConfigurationProtocols.CLIENTBOUND_TEMPLATE.details());
   private static final Map<Integer, PacketType<?>> PLAY_IDS = ids(GameProtocols.CLIENTBOUND_TEMPLATE.details());

   private static Map<Integer, PacketType<?>> ids(net.minecraft.network.ProtocolInfo.Details details){
      Map<Integer, PacketType<?>> ids = new HashMap<>();
      details.listPackets((type, id) -> ids.put(id, type));
      return ids;
   }

   /** How much a slow bot reads each time it reads, twenty times a second: about 80 KB a second in all. */
   static final int SLOW_READ_BYTES = 4096;

   final String name;
   // A slow bot stands in for a player on a poor link: it only takes a little off the socket at a time
   private final boolean slow;
   private final String host;
   private final int port;
   private final Consumer<String> failed;
   private final ClientInformation information;

   private volatile Phase phase = Phase.LOGIN;
   private volatile boolean swinging;
   private volatile boolean throttled;
   private volatile ChannelHandlerContext context;
   private PositionMoveRotation position = new PositionMoveRotation(Vec3.ZERO, Vec3.ZERO, 0, 0);
   private boolean loadedSent;
   private int pendingTeleport = -1;
   private int compressionThreshold;
   private volatile long packetsRead;

   Bot(String name, String host, int port, boolean slow, Consumer<String> failed){
      this(name, host, port, slow, NARROW_VIEW, failed);
   }

   /** @param viewDistance the view the bot asks the server for, in chunks */
   Bot(String name, String host, int port, boolean slow, int viewDistance, Consumer<String> failed){
      this.information = new ClientInformation("en_us", viewDistance, ChatVisiblity.FULL, true, 0x7f, HumanoidArm.RIGHT, false, true, ParticleStatus.ALL);
      this.slow = slow;
      this.name = name;
      this.host = host;
      this.port = port;
      this.failed = failed;
   }

   Phase phase(){
      return phase;
   }

   long packetsRead(){
      return packetsRead;
   }

   /** While on, the bot swings its arm twenty times a second, which the server tells every player who can see it. */
   void setSwinging(boolean swinging){
      this.swinging = swinging;
   }

   // ─── Netty ──────────────────────────────────────────────────────────

   @Override
   public void channelActive(ChannelHandlerContext ctx){
      context = ctx;
      send(HANDSHAKE_OUT, new ClientIntentionPacket(SharedConstants.getCurrentVersion().protocolVersion(), host, port, ClientIntent.LOGIN));
      // An offline-mode server takes whatever id the client offers
      send(LOGIN_OUT, new ServerboundHelloPacket(name, UUID.nameUUIDFromBytes(("PulseNetBot:" + name).getBytes())));
      ctx.executor().scheduleAtFixedRate(this::tick, 50, 50, TimeUnit.MILLISECONDS);
      if(!slow){
         ctx.read();
      }
   }

   boolean isSlow(){
      return slow;
   }

   @Override
   public void channelRead(ChannelHandlerContext ctx, Object message){
      ByteBuf frame = (ByteBuf) message;
      try{
         packetsRead++;
         switch(phase){
            case LOGIN -> readLogin(ctx, frame);
            case CONFIGURATION -> readConfiguration(new FriendlyByteBuf(frame));
            case PLAY -> readPlay(new FriendlyByteBuf(frame));
            case CLOSED -> {
            }
         }
      }catch(RuntimeException e){
         fail("could not read a packet while in " + phase + ": " + e);
         ctx.close();
      }finally{
         frame.release();
      }
   }

   @Override
   public void channelReadComplete(ChannelHandlerContext ctx){
      // An ordinary bot, and a slow one that has not been slowed down yet, reads on as fast as data arrives
      if(!slow || (phase != Phase.CLOSED && !throttled)){
         ctx.read();
      }
   }

   /** From now on a slow bot reads only a little each tick. Does nothing to an ordinary one. */
   void setThrottled(boolean throttled){
      this.throttled = throttled;
      ChannelHandlerContext ctx = context;
      if(!throttled && ctx != null){
         ctx.executor().execute(ctx::read);
      }
   }

   @Override
   public void channelInactive(ChannelHandlerContext ctx){
      if(phase != Phase.CLOSED && phase != Phase.PLAY){
         fail("the server closed the connection during " + phase);
      }
      phase = Phase.CLOSED;
   }

   @Override
   public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause){
      fail(String.valueOf(cause));
      ctx.close();
   }

   private void tick(){
      // The channel does not read by itself. A slow bot asks for one small read a tick, once it is in the world;
      // until then it reads as fast as any other, or it would never get through the chunks sent on joining
      ChannelHandlerContext ctx = context;
      if(slow && ctx != null && (phase != Phase.PLAY || throttled)){
         ctx.read();
      }
      if(phase != Phase.PLAY) return;
      if(pendingTeleport >= 0){
         // The confirmation says where the client now is, and the server moves its chunk view from that
         Vec3 at = position.position();
         send(PLAY_OUT, new ServerboundAcceptTeleportationPacket(pendingTeleport, at.x, at.y, at.z, position.yRot(), position.xRot()));
         pendingTeleport = -1;
         if(!loadedSent){
            loadedSent = true;
            send(PLAY_OUT, new ServerboundPlayerLoadedPacket());
         }
      }
      if(swinging){
         send(PLAY_OUT, ServerboundPunchPacket.INSTANCE);
      }
   }

   // ─── Login ──────────────────────────────────────────────────────────

   private void readLogin(ChannelHandlerContext ctx, ByteBuf frame){
      Packet<?> packet = LOGIN_IN.decode(frame);
      switch(packet){
         // Only says what the threshold will be. Compression starts with the packet that ends the login
         case ClientboundSetupCompressionPacket compression -> compressionThreshold = compression.compressionThreshold();
         case ClientboundCustomQueryPacket query -> send(LOGIN_OUT, new ServerboundCustomQueryAnswerPacket(query.transactionId(), null));
         case ClientboundLoginFinishedPacket finished -> {
            // The order a real client keeps: what arrives from here on is compressed, the acknowledgement
            // goes out uncompressed, and everything sent after it is compressed
            boolean compress = ConnectionOptionsPacket.isCompression(finished.options());
            if(compress){
               ctx.pipeline().addAfter("splitter", "decompress", new CompressionDecoder(compressionThreshold, false));
            }
            send(LOGIN_OUT, ServerboundLoginAcknowledgedPacket.INSTANCE);
            if(compress){
               ctx.pipeline().addAfter("prepender", "compress", new CompressionEncoder(compressionThreshold));
            }
            phase = Phase.CONFIGURATION;
            send(CONFIGURATION_OUT, new ServerboundClientInformationPacket(this.information));
         }
         case ClientboundLoginDisconnectPacket disconnect -> {
            fail("refused at login: " + disconnect.reason().getString());
            ctx.close();
         }
         default -> {
            // An encryption request, which only an online-mode server sends
            fail("unexpected login packet " + packet.getClass().getSimpleName());
            ctx.close();
         }
      }
   }

   // ─── Configuration ──────────────────────────────────────────────────

   private void readConfiguration(FriendlyByteBuf buf){
      PacketType<?> type = CONFIGURATION_IDS.get(VarInt.read(buf));
      if(type == ConfigurationPacketTypes.CLIENTBOUND_SELECT_KNOWN_PACKS){
         // Claiming to know every pack means the server sends the least registry data, which is thrown away anyway
         send(CONFIGURATION_OUT, new ServerboundSelectKnownPacks(ClientboundSelectKnownPacks.STREAM_CODEC.decode(buf).knownPacks()));
      }else if(type == ConfigurationPacketTypes.CLIENTBOUND_CODE_OF_CONDUCT){
         send(CONFIGURATION_OUT, ServerboundAcceptCodeOfConductPacket.INSTANCE);
      }else if(type == ConfigurationPacketTypes.CLIENTBOUND_FINISH_CONFIGURATION){
         send(CONFIGURATION_OUT, ServerboundFinishConfigurationPacket.INSTANCE);
         phase = Phase.PLAY;
      }else if(type == CookiePacketTypes.CLIENTBOUND_COOKIE_REQUEST){
         send(CONFIGURATION_OUT, new ServerboundCookieResponsePacket(ClientboundCookieRequestPacket.STREAM_CODEC.decode(buf).key(), null));
      }else if(type == CommonPacketTypes.CLIENTBOUND_DISCONNECT){
         fail("disconnected during configuration: " + ClientboundDisconnectPacket.STREAM_CODEC.decode(buf).reason().getString());
         context.close();
      }else{
         readCommon(type, buf, CONFIGURATION_OUT);
      }
   }

   // ─── Play ───────────────────────────────────────────────────────────

   private void readPlay(FriendlyByteBuf buf){
      PacketType<?> type = PLAY_IDS.get(VarInt.read(buf));
      if(type == GamePacketTypes.CLIENTBOUND_PLAYER_POSITION){
         ClientboundPlayerPositionPacket teleport = ClientboundPlayerPositionPacket.STREAM_CODEC.decode(buf);
         position = PositionMoveRotation.calculateAbsolute(position, teleport.change(), teleport.relatives());
         // Answered on the bot's next tick, as a client would. An answer sent the instant the packet arrives can
         // reach the server before it has ticked the new player once, and it then reads the move as far too fast
         pendingTeleport = teleport.id();
      }else if(type == GamePacketTypes.CLIENTBOUND_CHUNK_BATCH_FINISHED){
         send(PLAY_OUT, new ServerboundChunkBatchReceivedPacket(CHUNKS_PER_TICK));
      }else if(type == CommonPacketTypes.CLIENTBOUND_DISCONNECT){
         // The reason is written with the server's registries here, so it is not read
         phase = Phase.CLOSED;
         context.close();
      }else if(type == GamePacketTypes.CLIENTBOUND_START_CONFIGURATION){
         fail("the server asked to configure again, which a bot does not do");
         context.close();
      }else{
         readCommon(type, buf, PLAY_OUT);
      }
   }

   /** The packets that mean the same thing during configuration and play. Anything else is dropped unread. */
   @SuppressWarnings({"unchecked", "rawtypes"})
   private void readCommon(PacketType<?> type, FriendlyByteBuf buf, StreamCodec codec){
      if(type == CommonPacketTypes.CLIENTBOUND_KEEP_ALIVE){
         send(codec, new ServerboundKeepAlivePacket(ClientboundKeepAlivePacket.STREAM_CODEC.decode(buf).getId()));
      }else if(type == CommonPacketTypes.CLIENTBOUND_PING){
         send(codec, new ServerboundPongPacket(ClientboundPingPacket.STREAM_CODEC.decode(buf).getId()));
      }else if(type == CommonPacketTypes.CLIENTBOUND_RESOURCE_PACK_PUSH){
         // The pack is never fetched. The server only waits to be told it was
         UUID pack = ClientboundResourcePackPushPacket.STREAM_CODEC.decode(buf).id();
         send(codec, new ServerboundResourcePackPacket(pack, ServerboundResourcePackPacket.Action.ACCEPTED));
         send(codec, new ServerboundResourcePackPacket(pack, ServerboundResourcePackPacket.Action.DOWNLOADED));
         send(codec, new ServerboundResourcePackPacket(pack, ServerboundResourcePackPacket.Action.SUCCESSFULLY_LOADED));
      }
   }

   // ─── Sending ────────────────────────────────────────────────────────

   @SuppressWarnings({"unchecked", "rawtypes"})
   private void send(StreamCodec codec, Packet<?> packet){
      ChannelHandlerContext ctx = context;
      if(ctx == null || !ctx.channel().isActive()) return;
      ByteBuf buf = ctx.alloc().buffer();
      codec.encode(buf, packet);
      ctx.writeAndFlush(buf);
   }

   private void fail(String reason){
      if(phase != Phase.CLOSED){
         failed.accept(name + ": " + reason);
      }
   }
}

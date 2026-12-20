package net.borisshoes.pulsenet.network.probe;

import io.netty.util.AttributeKey;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

public class ClientProbe {
   
   public static final ClientProbe INSTANCE = new ClientProbe();
   
   public static final AttributeKey<Boolean> KEY = AttributeKey.valueOf("pulsenet_client_probe");
   
   private static class TypeCounter {
      final AtomicLong count = new AtomicLong();
      final AtomicLong bytes = new AtomicLong();
   }
   
   // Main thread
   private long startNanos = System.nanoTime();
   private boolean frameRunning;
   private long lastFrameStartNanos;
   private long frames;
   private long frameNanos;
   private long maxFrameNanos;
   private final long[] frameBuckets = new long[ClientProbeSnapshot.FRAME_BUCKET_MICROS.length + 1];
   private long handleNanos;
   private long maxHandleNanos;
   private long packetsHandled;
   private int handledThisFrame;
   private int maxPacketsInFrame;
   private long particleSamples;
   private long particleTotal;
   private int maxParticles;
   
   // Network thread
   private final AtomicLong netReads = new AtomicLong();
   private final AtomicLong netBytes = new AtomicLong();
   private final AtomicLong netNanos = new AtomicLong();
   private final Map<Object, TypeCounter> packetTypes = new ConcurrentHashMap<>();
   
   // Network thread writes, main thread reads
   private final Object chunkLock = new Object();
   private final ArrayDeque<ClientProbeSnapshot.ChunkBatch> chunkBatches = new ArrayDeque<>();
   private long chunkBatchCount;
   private long chunkBatchChunks;
   private long chunkBatchNanos;
   private float lastDesired = Float.NaN;
   private float minDesired = Float.NaN;
   
   ClientProbe(){
   }
   
   // ========== Main thread ==========
   public void frameStart(long nowNanos, int particles){
      if(frameRunning){
         long nanos = nowNanos - lastFrameStartNanos;
         frames++;
         frameNanos += nanos;
         maxFrameNanos = Math.max(maxFrameNanos, nanos);
         long micros = nanos / 1000;
         int bucket = 0;
         while(bucket < ClientProbeSnapshot.FRAME_BUCKET_MICROS.length && micros >= ClientProbeSnapshot.FRAME_BUCKET_MICROS[bucket]){
            bucket++;
         }
         frameBuckets[bucket]++;
      }
      lastFrameStartNanos = nowNanos;
      frameRunning = true;
      
      if(particles >= 0){
         particleSamples++;
         particleTotal += particles;
         maxParticles = Math.max(maxParticles, particles);
      }
   }
   
   public void packetHandled(){
      handledThisFrame++;
   }
   
   public void packetsHandledIn(long nanos){
      handleNanos += nanos;
      maxHandleNanos = Math.max(maxHandleNanos, nanos);
      packetsHandled += handledThisFrame;
      maxPacketsInFrame = Math.max(maxPacketsInFrame, handledThisFrame);
      handledThisFrame = 0;
   }
   
   // ========== Network thread ==========
   public void recordRead(int bytes, long nanos){
      netReads.incrementAndGet();
      netBytes.addAndGet(bytes);
      netNanos.addAndGet(nanos);
   }
   
   public void recordDecoded(Packet<?> packet, int bytes){
      Object key = packet instanceof ClientboundCustomPayloadPacket(CustomPacketPayload payload) ? payload.type() : packet.getClass();
      TypeCounter counter = packetTypes.get(key);
      if(counter == null){
         counter = packetTypes.computeIfAbsent(key, k -> new TypeCounter());
      }
      counter.count.incrementAndGet();
      counter.bytes.addAndGet(bytes);
   }
   
   public void recordChunkBatch(int chunks, long nanos, float desiredChunksPerTick){
      synchronized(chunkLock){
         chunkBatchCount++;
         chunkBatchChunks += chunks;
         chunkBatchNanos += nanos;
         lastDesired = desiredChunksPerTick;
         if(Float.isNaN(minDesired) || desiredChunksPerTick < minDesired){
            minDesired = desiredChunksPerTick;
         }
         if(chunkBatches.size() == ClientProbeSnapshot.MAX_CHUNK_BATCHES){
            chunkBatches.removeFirst();
         }
         chunkBatches.addLast(new ClientProbeSnapshot.ChunkBatch(chunks, nanos, desiredChunksPerTick));
      }
   }
   
   // ========== Reporting (main thread) ==========
   public ClientProbeSnapshot snapshot(){
      long packets = 0;
      long bytes = 0;
      List<ClientProbeSnapshot.PacketType> types = new ArrayList<>();
      for(Map.Entry<Object, TypeCounter> entry : packetTypes.entrySet()){
         long count = entry.getValue().count.get();
         long typeBytes = entry.getValue().bytes.get();
         packets += count;
         bytes += typeBytes;
         types.add(new ClientProbeSnapshot.PacketType(typeName(entry.getKey()), count, typeBytes));
      }
      types.sort(Comparator.comparingLong(ClientProbeSnapshot.PacketType::bytes).reversed());
      if(types.size() > ClientProbeSnapshot.MAX_PACKET_TYPES){
         types = types.subList(0, ClientProbeSnapshot.MAX_PACKET_TYPES);
      }
      
      synchronized(chunkLock){
         return new ClientProbeSnapshot((System.nanoTime() - startNanos) / 1.0e9, frames, frameNanos, maxFrameNanos, frameBuckets.clone(),
               handleNanos, maxHandleNanos, packetsHandled, maxPacketsInFrame, netReads.get(), netBytes.get(), netNanos.get(), packets, bytes,
               particleSamples, particleTotal, maxParticles, chunkBatchCount, chunkBatchChunks, chunkBatchNanos, lastDesired, minDesired,
               List.copyOf(chunkBatches), List.copyOf(types));
      }
   }
   
   public void reset(){
      startNanos = System.nanoTime();
      frameRunning = false;
      frames = 0;
      frameNanos = 0;
      maxFrameNanos = 0;
      Arrays.fill(frameBuckets, 0);
      handleNanos = 0;
      maxHandleNanos = 0;
      packetsHandled = 0;
      handledThisFrame = 0;
      maxPacketsInFrame = 0;
      particleSamples = 0;
      particleTotal = 0;
      maxParticles = 0;
      netReads.set(0);
      netBytes.set(0);
      netNanos.set(0);
      packetTypes.clear();
      synchronized(chunkLock){
         chunkBatches.clear();
         chunkBatchCount = 0;
         chunkBatchChunks = 0;
         chunkBatchNanos = 0;
         lastDesired = Float.NaN;
         minDesired = Float.NaN;
      }
   }
   
   private static String typeName(Object key){
      if(key instanceof Class<?> packetClass){
         return packetClass.getSimpleName();
      }
      return "ClientboundCustomPayloadPacket[" + ((CustomPacketPayload.Type<?>) key).id() + "]";
   }
}

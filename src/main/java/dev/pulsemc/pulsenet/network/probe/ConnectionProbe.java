package dev.pulsemc.pulsenet.network.probe;

import io.netty.util.AttributeKey;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicLongArray;

/**
 * Measured traffic for one connection. Unlike {@code Metrics}, every number here is counted
 * at the point the event happens, so it means the same thing with batching on or off.
 * <p>
 * Packet and wire counters are written from the connection's event loop, the send and chunk
 * ack counters from the server thread, and reports read them from any thread.
 */
public final class ConnectionProbe {

   public static final AttributeKey<ConnectionProbe> KEY = AttributeKey.valueOf("pulsenet_probe");

   // Upper bounds of the flush wait histogram; a final overflow bucket catches the rest
   static final long[] WAIT_BUCKET_MILLIS = {1, 5, 10, 25, 50, 100};

   private final Map<Object, TypeCounter> packetTypes = new ConcurrentHashMap<>();

   private final AtomicLong wireFrames = new AtomicLong();
   private final AtomicLong wireBytes = new AtomicLong();
   private final AtomicLong flushCalls = new AtomicLong();
   private final AtomicLong dataFlushes = new AtomicLong();
   private final AtomicLong offLoopTasks = new AtomicLong();

   // Send time of the oldest packet that has not been flushed yet, 0 when there is none
   private final AtomicLong oldestUnflushedNanos = new AtomicLong();
   private final AtomicLong waitSamples = new AtomicLong();
   private final AtomicLong waitTotalNanos = new AtomicLong();
   private final AtomicLong waitMaxNanos = new AtomicLong();
   private final AtomicLongArray waitBuckets = new AtomicLongArray(WAIT_BUCKET_MILLIS.length + 1);

   private final AtomicLong chunksEncoded = new AtomicLong();
   private final AtomicLong firstChunkNanos = new AtomicLong();
   private final AtomicLong lastChunkNanos = new AtomicLong();
   private final AtomicLong chunkAcks = new AtomicLong();
   private volatile float lastDesiredChunksPerTick = Float.NaN;
   private volatile float minDesiredChunksPerTick = Float.NaN;

   private volatile long startNanos = System.nanoTime();

   // Only touched on the event loop
   private boolean wroteSinceFlush = false;

   private static final class TypeCounter {
      final AtomicLong count = new AtomicLong();
      final AtomicLong bytes = new AtomicLong();
   }

   // ─── Recording ──────────────────────────────────────────────────────

   /** A packet was handed to the connection to be sent. */
   public void recordSent(){
      if(oldestUnflushedNanos.get() == 0){
         oldestUnflushedNanos.compareAndSet(0, System.nanoTime());
      }
   }

   /** A packet finished encoding. {@code bytes} is its size before compression. */
   public void recordEncoded(Packet<?> packet, int bytes){
      Object key = packet instanceof ClientboundCustomPayloadPacket(CustomPacketPayload payload) ? payload.type() : packet.getClass();
      TypeCounter counter = packetTypes.get(key);
      if(counter == null){
         counter = packetTypes.computeIfAbsent(key, k -> new TypeCounter());
      }
      counter.count.incrementAndGet();
      counter.bytes.addAndGet(bytes);

      if(packet instanceof ClientboundLevelChunkWithLightPacket){
         long now = System.nanoTime();
         firstChunkNanos.compareAndSet(0, now);
         lastChunkNanos.set(now);
         chunksEncoded.incrementAndGet();
      }
   }

   /** A finished frame reached the head of the pipeline. {@code bytes} is what goes to the socket. */
   void recordWireWrite(int bytes){
      wireFrames.incrementAndGet();
      wireBytes.addAndGet(bytes);
      wroteSinceFlush = true;
   }

   /** A flush reached the head of the pipeline. Only flushes that carry data can cost a syscall. */
   void recordFlush(){
      flushCalls.incrementAndGet();
      if(!wroteSinceFlush) return;
      wroteSinceFlush = false;
      dataFlushes.incrementAndGet();

      long sent = oldestUnflushedNanos.getAndSet(0);
      if(sent != 0){
         recordWait(System.nanoTime() - sent);
      }
   }

   /** Work was submitted to the event loop from another thread. */
   public void recordOffLoopTask(){
      offLoopTasks.incrementAndGet();
   }

   /** The client acknowledged a chunk batch and reported the rate it wants. */
   public void recordChunkAck(float desiredChunksPerTick){
      chunkAcks.incrementAndGet();
      lastDesiredChunksPerTick = desiredChunksPerTick;
      if(Float.isNaN(minDesiredChunksPerTick) || desiredChunksPerTick < minDesiredChunksPerTick){
         minDesiredChunksPerTick = desiredChunksPerTick;
      }
   }

   private void recordWait(long nanos){
      waitSamples.incrementAndGet();
      waitTotalNanos.addAndGet(nanos);
      waitMaxNanos.accumulateAndGet(nanos, Math::max);

      long millis = nanos / 1_000_000L;
      int bucket = 0;
      while(bucket < WAIT_BUCKET_MILLIS.length && millis >= WAIT_BUCKET_MILLIS[bucket]){
         bucket++;
      }
      waitBuckets.incrementAndGet(bucket);
   }

   // ─── Reporting ──────────────────────────────────────────────────────

   long startNanos(){
      return startNanos;
   }

   /** Adds this connection's totals to the snapshot. */
   void addTo(ProbeSnapshot snapshot){
      packetTypes.forEach((key, counter) -> snapshot.addPacketType(typeName(key), counter.count.get(), counter.bytes.get()));

      snapshot.wireFrames += wireFrames.get();
      snapshot.wireBytes += wireBytes.get();
      snapshot.flushCalls += flushCalls.get();
      snapshot.dataFlushes += dataFlushes.get();
      snapshot.offLoopTasks += offLoopTasks.get();

      snapshot.waitSamples += waitSamples.get();
      snapshot.waitTotalNanos += waitTotalNanos.get();
      snapshot.waitMaxNanos = Math.max(snapshot.waitMaxNanos, waitMaxNanos.get());
      for(int i = 0; i < waitBuckets.length(); i++){
         snapshot.waitBuckets[i] += waitBuckets.get(i);
      }

      snapshot.addChunks(chunksEncoded.get(), firstChunkNanos.get(), lastChunkNanos.get());
      snapshot.addChunkAcks(chunkAcks.get(), lastDesiredChunksPerTick, minDesiredChunksPerTick);
   }

   /** Clears the counters so a new measurement window can start. */
   void reset(){
      packetTypes.clear();
      wireFrames.set(0);
      wireBytes.set(0);
      flushCalls.set(0);
      dataFlushes.set(0);
      offLoopTasks.set(0);
      oldestUnflushedNanos.set(0);
      waitSamples.set(0);
      waitTotalNanos.set(0);
      waitMaxNanos.set(0);
      for(int i = 0; i < waitBuckets.length(); i++){
         waitBuckets.set(i, 0);
      }
      chunksEncoded.set(0);
      firstChunkNanos.set(0);
      lastChunkNanos.set(0);
      chunkAcks.set(0);
      lastDesiredChunksPerTick = Float.NaN;
      minDesiredChunksPerTick = Float.NaN;
      startNanos = System.nanoTime();
   }

   private static String typeName(Object key){
      if(key instanceof Class<?> packetClass){
         return packetClass.getSimpleName();
      }
      return "ClientboundCustomPayloadPacket[" + ((CustomPacketPayload.Type<?>) key).id() + "]";
   }
}

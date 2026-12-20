package net.borisshoes.pulsenet.network.probe;

import io.netty.buffer.ByteBuf;
import io.netty.util.AttributeKey;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.network.VarInt;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundChunkBatchFinishedPacket;
import net.minecraft.network.protocol.game.ClientboundChunkBatchStartPacket;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicLongArray;

public class ConnectionProbe {
   
   public static final AttributeKey<ConnectionProbe> KEY = AttributeKey.valueOf("pulsenet_probe");
   
   static final long[] WAIT_BUCKET_MILLIS = {1, 5, 10, 25, 50, 100};
   
   static final int[] RUN_BUCKET_MIN = {1, 2, 4, 8, 16, 32, 64, 128};
   
   public static volatile int compressionThreshold = 256;
   
   private final Map<Object, TypeCounter> packetTypes = new ConcurrentHashMap<>();
   private final Map<Class<?>, AtomicLong> immediateTypes = new ConcurrentHashMap<>();
   
   private final AtomicLong wireFrames = new AtomicLong();
   private final AtomicLong wireBytes = new AtomicLong();
   private final AtomicLong flushCalls = new AtomicLong();
   private final AtomicLong dataFlushes = new AtomicLong();
   private final AtomicLong offLoopTasks = new AtomicLong();
   
   private final AtomicLong oldestUnflushedNanos = new AtomicLong();
   private final AtomicLong waitSamples = new AtomicLong();
   private final AtomicLong waitTotalNanos = new AtomicLong();
   private final AtomicLong waitMaxNanos = new AtomicLong();
   private final AtomicLongArray waitBuckets = new AtomicLongArray(WAIT_BUCKET_MILLIS.length + 1);
   
   private final AtomicLong flushRequestedNanos = new AtomicLong();
   private final AtomicLong flushDelaySamples = new AtomicLong();
   private final AtomicLong flushDelayTotalNanos = new AtomicLong();
   private final AtomicLong flushDelayMaxNanos = new AtomicLong();
   private final AtomicLongArray flushDelayBuckets = new AtomicLongArray(WAIT_BUCKET_MILLIS.length + 1);
   
   private final AtomicLong chunksEncoded = new AtomicLong();
   private final AtomicLong firstChunkNanos = new AtomicLong();
   private final AtomicLong lastChunkNanos = new AtomicLong();
   private final AtomicLong chunkAcks = new AtomicLong();
   private volatile float lastDesiredChunksPerTick = Float.NaN;
   private volatile float minDesiredChunksPerTick = Float.NaN;
   
   // ========== Counters that size later work ==========
   private final AtomicLong immediateSends = new AtomicLong();
   private final AtomicLong offThreadSends = new AtomicLong();
   
   private final AtomicLong bundlesSent = new AtomicLong();
   private final AtomicLong bundlesAfterBundle = new AtomicLong();
   private final AtomicLong bundleSubPackets = new AtomicLong();
   
   private final AtomicLong batchWindowChunkBytes = new AtomicLong();
   private final AtomicLong batchWindowOtherPackets = new AtomicLong();
   private final AtomicLong batchWindowOtherBytes = new AtomicLong();
   
   private final AtomicLong particlePackets = new AtomicLong();
   private final AtomicLong particleBytes = new AtomicLong();
   private final AtomicLongArray particleRuns = new AtomicLongArray(RUN_BUCKET_MIN.length);
   private final AtomicLong particlesInRuns = new AtomicLong();
   
   private final AtomicLong entityUpdates = new AtomicLong();
   private final AtomicLong entityRepeats = new AtomicLong();
   
   private final AtomicLong smallPackets = new AtomicLong();
   private final AtomicLong smallBytes = new AtomicLong();
   
   private final AtomicLong backlogSamples = new AtomicLong();
   private final AtomicLong backlogNonZero = new AtomicLong();
   private final AtomicLong backlogTotalBytes = new AtomicLong();
   private final AtomicLong backlogMaxBytes = new AtomicLong();
   
   private volatile long startNanos = System.nanoTime();
   
   // Only touched on the event loop
   private boolean wroteSinceFlush = false;
   private boolean inChunkBatch = false;
   private long runKey;
   private int runLength;
   private final LongOpenHashSet entitiesSinceFlush = new LongOpenHashSet();
   
   // Only touched by the thread that sends, which is the server thread for nearly every packet
   private boolean lastSendWasBundle = false;
   
   private static class TypeCounter {
      final AtomicLong count = new AtomicLong();
      final AtomicLong bytes = new AtomicLong();
   }
   
   // ========== Recording ==========
   public void recordSend(Packet<?> packet, boolean flush, boolean onServerThread){
      recordSent();
      if(!onServerThread){
         offThreadSends.incrementAndGet();
      }else if(flush){
         immediateSends.incrementAndGet();
         immediateTypes.computeIfAbsent(packet.getClass(), k -> new AtomicLong()).incrementAndGet();
      }
      
      if(packet instanceof BundlePacket<?> bundle){
         bundlesSent.incrementAndGet();
         if(lastSendWasBundle){
            bundlesAfterBundle.incrementAndGet();
         }
         long subPackets = 0;
         for(Packet<?> ignored : bundle.subPackets()){
            subPackets++;
         }
         bundleSubPackets.addAndGet(subPackets);
         lastSendWasBundle = true;
      }else{
         lastSendWasBundle = false;
      }
   }
   
   public void recordSent(){
      if(oldestUnflushedNanos.get() == 0){
         oldestUnflushedNanos.compareAndSet(0, System.nanoTime());
      }
   }
   
   public void recordBacklog(long pendingBytes){
      backlogSamples.incrementAndGet();
      if(pendingBytes > 0){
         backlogNonZero.incrementAndGet();
         backlogTotalBytes.addAndGet(pendingBytes);
         backlogMaxBytes.accumulateAndGet(pendingBytes, Math::max);
      }
   }
   
   public void recordEncoded(Packet<?> packet, ByteBuf encoded){
      int bytes = encoded.readableBytes();
      recordEncoded(packet, bytes);
      
      if(bytes < compressionThreshold){
         smallPackets.incrementAndGet();
         smallBytes.addAndGet(bytes);
      }
      recordBatchWindow(packet, bytes);
      recordParticleRun(packet, encoded, bytes);
      recordEntityUpdate(packet);
   }
   
   private void recordBatchWindow(Packet<?> packet, int bytes){
      if(packet instanceof ClientboundChunkBatchStartPacket){
         inChunkBatch = true;
      }else if(packet instanceof ClientboundChunkBatchFinishedPacket){
         inChunkBatch = false;
      }else if(inChunkBatch){
         if(packet instanceof ClientboundLevelChunkWithLightPacket){
            batchWindowChunkBytes.addAndGet(bytes);
         }else{
            batchWindowOtherPackets.incrementAndGet();
            batchWindowOtherBytes.addAndGet(bytes);
         }
      }
   }
   
   private void recordParticleRun(Packet<?> packet, ByteBuf encoded, int bytes){
      if(!(packet instanceof ClientboundLevelParticlesPacket particles)){
         endParticleRun();
         return;
      }
      particlePackets.incrementAndGet();
      particleBytes.addAndGet(bytes);
      
      long key = particleKey(encoded, bytes, particles.count());
      if(runLength > 0 && key == runKey){
         runLength++;
      }else{
         endParticleRun();
         runKey = key;
         runLength = 1;
      }
   }
   
   // The encoded packet ends with the position (3 doubles), 6 floats, the count and the randomisation mode
   static long particleKey(ByteBuf encoded, int bytes, int count){
      int afterPosition = 24 + VarInt.getByteSize(count) + 1;
      int positionStart = bytes - afterPosition - 24;
      if(positionStart < 0) return bytes;
      
      int start = encoded.readerIndex();
      long hash = 0xcbf29ce484222325L;
      for(int i = 0; i < bytes; i++){
         if(i >= positionStart && i < positionStart + 24) continue;
         hash ^= encoded.getByte(start + i) & 0xff;
         hash *= 0x100000001b3L;
      }
      return hash;
   }
   
   private void endParticleRun(){
      if(runLength == 0) return;
      int bucket = RUN_BUCKET_MIN.length - 1;
      while(bucket > 0 && runLength < RUN_BUCKET_MIN[bucket]){
         bucket--;
      }
      particleRuns.incrementAndGet(bucket);
      if(runLength > 1){
         particlesInRuns.addAndGet(runLength);
      }
      runLength = 0;
   }
   
   private void recordEntityUpdate(Packet<?> packet){
      long key;
      if(packet instanceof ClientboundSetEntityDataPacket data){
         key = data.id() & 0xffffffffL;
      }else if(packet instanceof ClientboundSetEntityMotionPacket motion){
         key = (1L << 32) | (motion.id() & 0xffffffffL);
      }else if(packet instanceof ClientboundEntityPositionSyncPacket position){
         key = (2L << 32) | (position.id() & 0xffffffffL);
      }else{
         return;
      }
      entityUpdates.incrementAndGet();
      if(!entitiesSinceFlush.add(key)){
         entityRepeats.incrementAndGet();
      }
   }
   
   void recordEncoded(Packet<?> packet, int bytes){
      Object key = typeKey(packet);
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
   
   void recordWireWrite(int bytes){
      wireFrames.incrementAndGet();
      wireBytes.addAndGet(bytes);
      wroteSinceFlush = true;
   }
   
   void recordFlush(){
      flushCalls.incrementAndGet();
      long requested = flushRequestedNanos.getAndSet(0);
      if(requested != 0){
         long nanos = System.nanoTime() - requested;
         flushDelaySamples.incrementAndGet();
         flushDelayTotalNanos.addAndGet(nanos);
         flushDelayMaxNanos.accumulateAndGet(nanos, Math::max);
         flushDelayBuckets.incrementAndGet(bucketOf(nanos));
      }
      if(!wroteSinceFlush) return;
      wroteSinceFlush = false;
      dataFlushes.incrementAndGet();
      entitiesSinceFlush.clear();
      
      long sent = oldestUnflushedNanos.getAndSet(0);
      if(sent != 0){
         recordWait(System.nanoTime() - sent);
      }
   }
   
   public void recordFlushRequested(){
      flushRequestedNanos.compareAndSet(0, System.nanoTime());
   }
   
   public void recordOffLoopTask(){
      offLoopTasks.incrementAndGet();
   }
   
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
      
      waitBuckets.incrementAndGet(bucketOf(nanos));
   }
   
   private static int bucketOf(long nanos){
      long millis = nanos / 1_000_000L;
      int bucket = 0;
      while(bucket < WAIT_BUCKET_MILLIS.length && millis >= WAIT_BUCKET_MILLIS[bucket]){
         bucket++;
      }
      return bucket;
   }
   
   // ========== Reporting ==========
   long startNanos(){
      return startNanos;
   }
   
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
      snapshot.flushDelaySamples += flushDelaySamples.get();
      snapshot.flushDelayTotalNanos += flushDelayTotalNanos.get();
      snapshot.flushDelayMaxNanos = Math.max(snapshot.flushDelayMaxNanos, flushDelayMaxNanos.get());
      for(int i = 0; i < flushDelayBuckets.length(); i++){
         snapshot.flushDelayBuckets[i] += flushDelayBuckets.get(i);
      }
      
      snapshot.addChunks(chunksEncoded.get(), firstChunkNanos.get(), lastChunkNanos.get());
      snapshot.addChunkAcks(chunkAcks.get(), lastDesiredChunksPerTick, minDesiredChunksPerTick);
      
      snapshot.immediateSends += immediateSends.get();
      immediateTypes.forEach((type, count) -> snapshot.addImmediateType(typeName(type), count.get()));
      snapshot.offThreadSends += offThreadSends.get();
      snapshot.bundlesSent += bundlesSent.get();
      snapshot.bundlesAfterBundle += bundlesAfterBundle.get();
      snapshot.bundleSubPackets += bundleSubPackets.get();
      snapshot.batchWindowChunkBytes += batchWindowChunkBytes.get();
      snapshot.batchWindowOtherPackets += batchWindowOtherPackets.get();
      snapshot.batchWindowOtherBytes += batchWindowOtherBytes.get();
      snapshot.particlePackets += particlePackets.get();
      snapshot.particleBytes += particleBytes.get();
      for(int i = 0; i < particleRuns.length(); i++){
         snapshot.particleRuns[i] += particleRuns.get(i);
      }
      snapshot.particlesInRuns += particlesInRuns.get();
      snapshot.entityUpdates += entityUpdates.get();
      snapshot.entityRepeats += entityRepeats.get();
      snapshot.smallPackets += smallPackets.get();
      snapshot.smallBytes += smallBytes.get();
      snapshot.backlogSamples += backlogSamples.get();
      snapshot.backlogNonZero += backlogNonZero.get();
      snapshot.backlogTotalBytes += backlogTotalBytes.get();
      snapshot.backlogMaxBytes = Math.max(snapshot.backlogMaxBytes, backlogMaxBytes.get());
   }
   
   public long[] particleTotals(){
      return new long[]{particlePackets.get(), particleBytes.get()};
   }
   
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
      flushRequestedNanos.set(0);
      flushDelaySamples.set(0);
      flushDelayTotalNanos.set(0);
      flushDelayMaxNanos.set(0);
      for(int i = 0; i < flushDelayBuckets.length(); i++){
         flushDelayBuckets.set(i, 0);
      }
      immediateTypes.clear();
      chunksEncoded.set(0);
      firstChunkNanos.set(0);
      lastChunkNanos.set(0);
      chunkAcks.set(0);
      lastDesiredChunksPerTick = Float.NaN;
      minDesiredChunksPerTick = Float.NaN;
      for(AtomicLong counter : new AtomicLong[]{immediateSends, offThreadSends, bundlesSent, bundlesAfterBundle, bundleSubPackets,
            batchWindowChunkBytes, batchWindowOtherPackets, batchWindowOtherBytes, particlePackets, particleBytes, particlesInRuns,
            entityUpdates, entityRepeats, smallPackets, smallBytes, backlogSamples, backlogNonZero, backlogTotalBytes, backlogMaxBytes}){
         counter.set(0);
      }
      for(int i = 0; i < particleRuns.length(); i++){
         particleRuns.set(i, 0);
      }
      startNanos = System.nanoTime();
   }
   
   static Object typeKey(Packet<?> packet){
      return packet instanceof ClientboundCustomPayloadPacket(CustomPacketPayload payload) ? payload.type() : packet.getClass();
   }
   
   static String typeName(Object key){
      if(key instanceof Class<?> packetClass){
         return packetClass.getSimpleName();
      }
      return "ClientboundCustomPayloadPacket[" + ((CustomPacketPayload.Type<?>) key).id() + "]";
   }
}

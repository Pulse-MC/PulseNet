package net.borisshoes.pulsenet.network.probe;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public record ClientProbeSnapshot(
      double elapsedSeconds,
      long frames,
      long frameNanos,
      long maxFrameNanos,
      long[] frameBuckets,
      long handleNanos,
      long maxHandleNanos,
      long packetsHandled,
      int maxPacketsInFrame,
      long netReads,
      long netBytes,
      long netNanos,
      long packetsDecoded,
      long decodedBytes,
      long particleSamples,
      long particleTotal,
      int maxParticles,
      long chunkBatchCount,
      long chunkBatchChunks,
      long chunkBatchNanos,
      float lastDesiredChunksPerTick,
      float minDesiredChunksPerTick,
      List<ChunkBatch> chunkBatches,
      List<PacketType> packetTypes
) {
   
   // 120, 60, 30, 20 and 10 frames a second
   public static final long[] FRAME_BUCKET_MICROS = {8334, 16667, 33334, 50000, 100000};
   
   public static final int MAX_CHUNK_BATCHES = 128;
   public static final int MAX_PACKET_TYPES = 40;
   private static final int MAX_NAME_LENGTH = 128;
   
   public record ChunkBatch(int chunks, long nanos, float desiredChunksPerTick) {
   }
   
   public record PacketType(String name, long count, long bytes) {
   }
   
   public static final StreamCodec<FriendlyByteBuf, ClientProbeSnapshot> CODEC = StreamCodec.of(ClientProbeSnapshot::write, ClientProbeSnapshot::read);
   
   private static void write(FriendlyByteBuf buf, ClientProbeSnapshot s){
      buf.writeDouble(s.elapsedSeconds);
      buf.writeVarLong(s.frames);
      buf.writeVarLong(s.frameNanos);
      buf.writeVarLong(s.maxFrameNanos);
      buf.writeVarInt(s.frameBuckets.length);
      for(long bucket : s.frameBuckets){
         buf.writeVarLong(bucket);
      }
      buf.writeVarLong(s.handleNanos);
      buf.writeVarLong(s.maxHandleNanos);
      buf.writeVarLong(s.packetsHandled);
      buf.writeVarInt(s.maxPacketsInFrame);
      buf.writeVarLong(s.netReads);
      buf.writeVarLong(s.netBytes);
      buf.writeVarLong(s.netNanos);
      buf.writeVarLong(s.packetsDecoded);
      buf.writeVarLong(s.decodedBytes);
      buf.writeVarLong(s.particleSamples);
      buf.writeVarLong(s.particleTotal);
      buf.writeVarInt(s.maxParticles);
      buf.writeVarLong(s.chunkBatchCount);
      buf.writeVarLong(s.chunkBatchChunks);
      buf.writeVarLong(s.chunkBatchNanos);
      buf.writeFloat(s.lastDesiredChunksPerTick);
      buf.writeFloat(s.minDesiredChunksPerTick);
      buf.writeVarInt(s.chunkBatches.size());
      for(ChunkBatch batch : s.chunkBatches){
         buf.writeVarInt(batch.chunks);
         buf.writeVarLong(batch.nanos);
         buf.writeFloat(batch.desiredChunksPerTick);
      }
      buf.writeVarInt(s.packetTypes.size());
      for(PacketType type : s.packetTypes){
         buf.writeUtf(type.name, MAX_NAME_LENGTH);
         buf.writeVarLong(type.count);
         buf.writeVarLong(type.bytes);
      }
   }
   
   // The server reads this from a client: check every length before allocating
   private static ClientProbeSnapshot read(FriendlyByteBuf buf){
      double elapsedSeconds = buf.readDouble();
      long frames = buf.readVarLong();
      long frameNanos = buf.readVarLong();
      long maxFrameNanos = buf.readVarLong();
      long[] frameBuckets = new long[checkedSize(buf.readVarInt(), FRAME_BUCKET_MICROS.length + 1)];
      for(int i = 0; i < frameBuckets.length; i++){
         frameBuckets[i] = buf.readVarLong();
      }
      long handleNanos = buf.readVarLong();
      long maxHandleNanos = buf.readVarLong();
      long packetsHandled = buf.readVarLong();
      int maxPacketsInFrame = buf.readVarInt();
      long netReads = buf.readVarLong();
      long netBytes = buf.readVarLong();
      long netNanos = buf.readVarLong();
      long packetsDecoded = buf.readVarLong();
      long decodedBytes = buf.readVarLong();
      long particleSamples = buf.readVarLong();
      long particleTotal = buf.readVarLong();
      int maxParticles = buf.readVarInt();
      long chunkBatchCount = buf.readVarLong();
      long chunkBatchChunks = buf.readVarLong();
      long chunkBatchNanos = buf.readVarLong();
      float lastDesired = buf.readFloat();
      float minDesired = buf.readFloat();
      int batchCount = checkedSize(buf.readVarInt(), MAX_CHUNK_BATCHES);
      List<ChunkBatch> chunkBatches = new ArrayList<>(batchCount);
      for(int i = 0; i < batchCount; i++){
         chunkBatches.add(new ChunkBatch(buf.readVarInt(), buf.readVarLong(), buf.readFloat()));
      }
      int typeCount = checkedSize(buf.readVarInt(), MAX_PACKET_TYPES);
      List<PacketType> packetTypes = new ArrayList<>(typeCount);
      for(int i = 0; i < typeCount; i++){
         packetTypes.add(new PacketType(buf.readUtf(MAX_NAME_LENGTH), buf.readVarLong(), buf.readVarLong()));
      }
      return new ClientProbeSnapshot(elapsedSeconds, frames, frameNanos, maxFrameNanos, frameBuckets, handleNanos, maxHandleNanos,
            packetsHandled, maxPacketsInFrame, netReads, netBytes, netNanos, packetsDecoded, decodedBytes, particleSamples, particleTotal,
            maxParticles, chunkBatchCount, chunkBatchChunks, chunkBatchNanos, lastDesired, minDesired, List.copyOf(chunkBatches), List.copyOf(packetTypes));
   }
   
   private static int checkedSize(int size, int max){
      if(size < 0 || size > max){
         throw new IllegalArgumentException("Probe report list of " + size + " entries, at most " + max + " allowed");
      }
      return size;
   }
   
   // ========== Derived values ==========
   public double framesPerSecond(){
      return frameNanos > 0 ? frames / (frameNanos / 1.0e9) : 0;
   }
   
   public double averageFrameMillis(){
      return frames > 0 ? frameNanos / (double) frames / 1.0e6 : 0;
   }
   
   public double maxFrameMillis(){
      return maxFrameNanos / 1.0e6;
   }
   
   public double averageHandleMillis(){
      return frames > 0 ? handleNanos / (double) frames / 1.0e6 : 0;
   }
   
   public double maxHandleMillis(){
      return maxHandleNanos / 1.0e6;
   }
   
   public double averagePacketsPerFrame(){
      return frames > 0 ? (double) packetsHandled / frames : 0;
   }
   
   public double netKilobytesPerSecond(){
      return elapsedSeconds > 0 ? netBytes / 1024.0 / elapsedSeconds : 0;
   }
   
   public double netThreadPercent(){
      return elapsedSeconds > 0 ? netNanos / 1.0e7 / elapsedSeconds : 0;
   }
   
   public double averageParticles(){
      return particleSamples > 0 ? (double) particleTotal / particleSamples : 0;
   }
   
   public double averageChunkMillis(){
      return chunkBatchChunks > 0 ? chunkBatchNanos / (double) chunkBatchChunks / 1.0e6 : 0;
   }
   
   public String frameHistogram(){
      StringBuilder out = new StringBuilder();
      for(int i = 0; i < frameBuckets.length; i++){
         if(i > 0) out.append(", ");
         out.append(frameBucketName(i)).append(": ").append(frameBuckets[i]);
      }
      return out.toString();
   }
   
   // ========== CSV ==========
   public void writeCsv(Path path, String label, String player) throws IOException{
      Files.createDirectories(path.getParent());
      try(PrintWriter out = new PrintWriter(Files.newBufferedWriter(path))){
         out.println("section,name,value");
         out.println("run,label," + label);
         out.println("run,side,client");
         out.println("run,player," + player);
         out.println("run,elapsed_seconds," + number(elapsedSeconds));
         out.println("frames,count," + frames);
         out.println("frames,per_second," + number(framesPerSecond()));
         out.println("frames,average_millis," + number(averageFrameMillis()));
         out.println("frames,max_millis," + number(maxFrameMillis()));
         for(int i = 0; i < frameBuckets.length; i++){
            out.println("frames," + frameBucketName(i) + "," + frameBuckets[i]);
         }
         out.println("packet_handling,average_millis_per_frame," + number(averageHandleMillis()));
         out.println("packet_handling,max_millis_in_a_frame," + number(maxHandleMillis()));
         out.println("packet_handling,packets," + packetsHandled);
         out.println("packet_handling,average_packets_per_frame," + number(averagePacketsPerFrame()));
         out.println("packet_handling,max_packets_in_a_frame," + maxPacketsInFrame);
         out.println("network_thread,reads," + netReads);
         out.println("network_thread,bytes," + netBytes);
         out.println("network_thread,percent_of_one_core," + number(netThreadPercent()));
         out.println("network_thread,packets_decoded," + packetsDecoded);
         out.println("network_thread,decoded_bytes," + decodedBytes);
         out.println("particles,frames_sampled," + particleSamples);
         out.println("particles,average_alive," + number(averageParticles()));
         out.println("particles,max_alive," + maxParticles);
         out.println("chunks,batches," + chunkBatchCount);
         out.println("chunks,chunks_in_batches," + chunkBatchChunks);
         out.println("chunks,average_millis_per_chunk," + number(averageChunkMillis()));
         out.println("chunks,last_desired_per_tick," + number(lastDesiredChunksPerTick));
         out.println("chunks,min_desired_per_tick," + number(minDesiredChunksPerTick));
         for(int i = 0; i < chunkBatches.size(); i++){
            ChunkBatch batch = chunkBatches.get(i);
            out.println("chunk_batch_chunks," + i + "," + batch.chunks);
            out.println("chunk_batch_millis," + i + "," + number(batch.nanos / 1.0e6));
            out.println("chunk_batch_desired_per_tick," + i + "," + number(batch.desiredChunksPerTick));
         }
         for(PacketType type : packetTypes){
            out.println("packet_count," + type.name + "," + type.count);
            out.println("packet_bytes," + type.name + "," + type.bytes);
         }
      }
   }
   
   private static String frameBucketName(int bucket){
      long[] bounds = FRAME_BUCKET_MICROS;
      double millis = bounds[Math.min(bucket, bounds.length - 1)] / 1000.0;
      return (bucket < bounds.length ? "<" : ">=") + String.format(Locale.ROOT, "%.1f", millis) + "ms";
   }
   
   private static String number(double value){
      return String.format(Locale.ROOT, "%.3f", value);
   }
}

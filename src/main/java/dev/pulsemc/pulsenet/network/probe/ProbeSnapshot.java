package dev.pulsemc.pulsenet.network.probe;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Totals for a measurement window, for one connection or all of them.
 */
public final class ProbeSnapshot {

   public record PacketTypeTotals(String name, long count, long bytes) {
   }

   private final Map<String, long[]> packetTypes = new HashMap<>();

   long wireFrames;
   long wireBytes;
   long flushCalls;
   long dataFlushes;
   long offLoopTasks;
   long waitSamples;
   long waitTotalNanos;
   long waitMaxNanos;
   final long[] waitBuckets = new long[ConnectionProbe.WAIT_BUCKET_MILLIS.length + 1];
   long chunksEncoded;
   long firstChunkNanos;
   long lastChunkNanos;
   long chunkAcks;
   float lastDesiredChunksPerTick = Float.NaN;
   float minDesiredChunksPerTick = Float.NaN;
   double elapsedSeconds;
   int connections;

   void addPacketType(String name, long count, long bytes){
      long[] totals = packetTypes.computeIfAbsent(name, k -> new long[2]);
      totals[0] += count;
      totals[1] += bytes;
   }

   void addChunks(long count, long first, long last){
      if(count == 0) return;
      chunksEncoded += count;
      firstChunkNanos = firstChunkNanos == 0 ? first : Math.min(firstChunkNanos, first);
      lastChunkNanos = Math.max(lastChunkNanos, last);
   }

   void addChunkAcks(long acks, float lastDesired, float minDesired){
      if(acks == 0) return;
      chunkAcks += acks;
      lastDesiredChunksPerTick = lastDesired;
      if(Float.isNaN(minDesiredChunksPerTick) || minDesired < minDesiredChunksPerTick){
         minDesiredChunksPerTick = minDesired;
      }
   }

   /** Folds a finished connection's totals into this one. */
   void merge(ProbeSnapshot other){
      other.packetTypes.forEach((name, totals) -> addPacketType(name, totals[0], totals[1]));
      wireFrames += other.wireFrames;
      wireBytes += other.wireBytes;
      flushCalls += other.flushCalls;
      dataFlushes += other.dataFlushes;
      offLoopTasks += other.offLoopTasks;
      waitSamples += other.waitSamples;
      waitTotalNanos += other.waitTotalNanos;
      waitMaxNanos = Math.max(waitMaxNanos, other.waitMaxNanos);
      for(int i = 0; i < waitBuckets.length; i++){
         waitBuckets[i] += other.waitBuckets[i];
      }
      addChunks(other.chunksEncoded, other.firstChunkNanos, other.lastChunkNanos);
      addChunkAcks(other.chunkAcks, other.lastDesiredChunksPerTick, other.minDesiredChunksPerTick);
   }

   // ─── Totals ─────────────────────────────────────────────────────────

   public double elapsedSeconds(){
      return elapsedSeconds;
   }

   public int connections(){
      return connections;
   }

   public long packets(){
      return packetTypes.values().stream().mapToLong(totals -> totals[0]).sum();
   }

   public long encodedBytes(){
      return packetTypes.values().stream().mapToLong(totals -> totals[1]).sum();
   }

   public long wireFrames(){
      return wireFrames;
   }

   public long wireBytes(){
      return wireBytes;
   }

   public long flushCalls(){
      return flushCalls;
   }

   public long dataFlushes(){
      return dataFlushes;
   }

   public long offLoopTasks(){
      return offLoopTasks;
   }

   public long chunksEncoded(){
      return chunksEncoded;
   }

   public long chunkAcks(){
      return chunkAcks;
   }

   public float lastDesiredChunksPerTick(){
      return lastDesiredChunksPerTick;
   }

   public float minDesiredChunksPerTick(){
      return minDesiredChunksPerTick;
   }

   // ─── Derived values ─────────────────────────────────────────────────

   public double perSecond(long total){
      return elapsedSeconds > 0 ? total / elapsedSeconds : 0;
   }

   /** Average packets carried by each flush that had data. */
   public double packetsPerDataFlush(){
      return dataFlushes > 0 ? (double) packets() / dataFlushes : 0;
   }

   /** Chunks per second between the first and last chunk, so idle time doesn't dilute it. */
   public double chunksPerSecondWhileLoading(){
      if(chunksEncoded < 2 || lastChunkNanos <= firstChunkNanos) return 0;
      return (chunksEncoded - 1) / ((lastChunkNanos - firstChunkNanos) / 1.0e9);
   }

   public double averageWaitMillis(){
      return waitSamples > 0 ? waitTotalNanos / (double) waitSamples / 1.0e6 : 0;
   }

   public double maxWaitMillis(){
      return waitMaxNanos / 1.0e6;
   }

   /** One line summary of the flush wait histogram, e.g. {@code <1ms: 4, <5ms: 12, >=100ms: 0}. */
   public String waitHistogram(){
      StringBuilder out = new StringBuilder();
      for(int i = 0; i < waitBuckets.length; i++){
         if(i > 0) out.append(", ");
         out.append(waitBucketName(i)).append(": ").append(waitBuckets[i]);
      }
      return out.toString();
   }

   /** Packet types sorted by the chosen column, largest first. */
   public List<PacketTypeTotals> packetTypes(boolean sortByBytes){
      List<PacketTypeTotals> types = new ArrayList<>();
      packetTypes.forEach((name, totals) -> types.add(new PacketTypeTotals(name, totals[0], totals[1])));
      types.sort(Comparator.comparingLong((PacketTypeTotals type) -> sortByBytes ? type.bytes() : type.count()).reversed());
      return types;
   }

   // ─── CSV ────────────────────────────────────────────────────────────

   /** Writes the window as {@code section,name,value} rows so runs can be compared side by side. */
   public void writeCsv(Path path, String label) throws IOException{
      Files.createDirectories(path.getParent());
      try(PrintWriter out = new PrintWriter(Files.newBufferedWriter(path))){
         out.println("section,name,value");
         out.println("run,label," + label);
         out.println("run,elapsed_seconds," + number(elapsedSeconds));
         out.println("run,connections," + connections);
         out.println("wire,frames," + wireFrames);
         out.println("wire,bytes," + wireBytes);
         out.println("wire,flush_calls," + flushCalls);
         out.println("wire,data_flushes," + dataFlushes);
         out.println("wire,off_loop_tasks," + offLoopTasks);
         out.println("wait,samples," + waitSamples);
         out.println("wait,average_millis," + number(averageWaitMillis()));
         out.println("wait,max_millis," + number(maxWaitMillis()));
         for(int i = 0; i < waitBuckets.length; i++){
            out.println("wait," + waitBucketName(i) + "," + waitBuckets[i]);
         }
         out.println("chunks,encoded," + chunksEncoded);
         out.println("chunks,per_second_while_loading," + number(chunksPerSecondWhileLoading()));
         out.println("chunks,acks," + chunkAcks);
         out.println("chunks,last_desired_per_tick," + number(lastDesiredChunksPerTick));
         out.println("chunks,min_desired_per_tick," + number(minDesiredChunksPerTick));
         for(PacketTypeTotals type : packetTypes(true)){
            out.println("packet_count," + type.name() + "," + type.count());
            out.println("packet_bytes," + type.name() + "," + type.bytes());
         }
      }
   }

   private static String waitBucketName(int bucket){
      long[] bounds = ConnectionProbe.WAIT_BUCKET_MILLIS;
      return bucket < bounds.length ? "<" + bounds[bucket] + "ms" : ">=" + bounds[bounds.length - 1] + "ms";
   }

   private static String number(double value){
      return String.format(Locale.ROOT, "%.3f", value);
   }
}

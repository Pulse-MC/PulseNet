package net.borisshoes.pulsenet.network.probe;

import net.borisshoes.pulsenet.network.NetworkThreads;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ProbeSnapshot {
   
   public record PacketTypeTotals(String name, long count, long bytes) {
   }
   
   private final Map<String, long[]> packetTypes = new HashMap<>();
   private final Map<String, Long> immediateTypes = new HashMap<>();
   
   long wireFrames;
   long wireBytes;
   long flushCalls;
   long dataFlushes;
   long offLoopTasks;
   long waitSamples;
   long waitTotalNanos;
   long waitMaxNanos;
   final long[] waitBuckets = new long[ConnectionProbe.WAIT_BUCKET_MILLIS.length + 1];
   long flushDelaySamples;
   long flushDelayTotalNanos;
   long flushDelayMaxNanos;
   final long[] flushDelayBuckets = new long[ConnectionProbe.WAIT_BUCKET_MILLIS.length + 1];
   long chunksEncoded;
   long firstChunkNanos;
   long lastChunkNanos;
   long chunkAcks;
   float lastDesiredChunksPerTick = Float.NaN;
   float minDesiredChunksPerTick = Float.NaN;
   double elapsedSeconds;
   int connections;
   
   long immediateSends;
   long offThreadSends;
   long bundlesSent;
   long bundlesAfterBundle;
   long bundleSubPackets;
   long batchWindowChunkBytes;
   long batchWindowOtherPackets;
   long batchWindowOtherBytes;
   long particlePackets;
   long particleBytes;
   final long[] particleRuns = new long[ConnectionProbe.RUN_BUCKET_MIN.length];
   long particlesInRuns;
   long entityUpdates;
   long entityRepeats;
   long smallPackets;
   long smallBytes;
   long backlogSamples;
   long backlogNonZero;
   long backlogTotalBytes;
   long backlogMaxBytes;
   
   private final Map<String, long[]> particleSettings = new LinkedHashMap<>();
   
   private final Map<String, String> notes = new LinkedHashMap<>();
   
   void addPacketType(String name, long count, long bytes){
      long[] totals = packetTypes.computeIfAbsent(name, k -> new long[2]);
      totals[0] += count;
      totals[1] += bytes;
   }
   
   void addImmediateType(String name, long count){
      if(count > 0){
         immediateTypes.merge(name, count, Long::sum);
      }
   }
   
   public List<Map.Entry<String, Long>> immediateTypes(){
      List<Map.Entry<String, Long>> types = new ArrayList<>(immediateTypes.entrySet());
      types.sort(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()));
      return types;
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
   
   void merge(ProbeSnapshot other){
      other.packetTypes.forEach((name, totals) -> addPacketType(name, totals[0], totals[1]));
      other.immediateTypes.forEach(this::addImmediateType);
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
      flushDelaySamples += other.flushDelaySamples;
      flushDelayTotalNanos += other.flushDelayTotalNanos;
      flushDelayMaxNanos = Math.max(flushDelayMaxNanos, other.flushDelayMaxNanos);
      for(int i = 0; i < flushDelayBuckets.length; i++){
         flushDelayBuckets[i] += other.flushDelayBuckets[i];
      }
      addChunks(other.chunksEncoded, other.firstChunkNanos, other.lastChunkNanos);
      addChunkAcks(other.chunkAcks, other.lastDesiredChunksPerTick, other.minDesiredChunksPerTick);
      
      immediateSends += other.immediateSends;
      offThreadSends += other.offThreadSends;
      bundlesSent += other.bundlesSent;
      bundlesAfterBundle += other.bundlesAfterBundle;
      bundleSubPackets += other.bundleSubPackets;
      batchWindowChunkBytes += other.batchWindowChunkBytes;
      batchWindowOtherPackets += other.batchWindowOtherPackets;
      batchWindowOtherBytes += other.batchWindowOtherBytes;
      particlePackets += other.particlePackets;
      particleBytes += other.particleBytes;
      for(int i = 0; i < particleRuns.length; i++){
         particleRuns[i] += other.particleRuns[i];
      }
      particlesInRuns += other.particlesInRuns;
      entityUpdates += other.entityUpdates;
      entityRepeats += other.entityRepeats;
      smallPackets += other.smallPackets;
      smallBytes += other.smallBytes;
      backlogSamples += other.backlogSamples;
      backlogNonZero += other.backlogNonZero;
      backlogTotalBytes += other.backlogTotalBytes;
      backlogMaxBytes = Math.max(backlogMaxBytes, other.backlogMaxBytes);
   }
   
   public void addNote(String name, String value){
      notes.put(name, value);
   }
   
   public void addParticleSetting(String setting, long packets, long bytes){
      long[] totals = particleSettings.computeIfAbsent(setting, k -> new long[3]);
      totals[0]++;
      totals[1] += packets;
      totals[2] += bytes;
   }
   
   // ========== Totals ==========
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
   
   // ========== Counters that size later work ==========
   public long immediateSends(){
      return immediateSends;
   }
   
   public long offThreadSends(){
      return offThreadSends;
   }
   
   public long bundlesSent(){
      return bundlesSent;
   }
   
   public long bundlesAfterBundle(){
      return bundlesAfterBundle;
   }
   
   public long bundleSubPackets(){
      return bundleSubPackets;
   }
   
   public long batchWindowChunkBytes(){
      return batchWindowChunkBytes;
   }
   
   public long batchWindowOtherPackets(){
      return batchWindowOtherPackets;
   }
   
   public long batchWindowOtherBytes(){
      return batchWindowOtherBytes;
   }
   
   public long particlePackets(){
      return particlePackets;
   }
   
   public long particleBytes(){
      return particleBytes;
   }
   
   public long particlesInRuns(){
      return particlesInRuns;
   }
   
   public long entityUpdates(){
      return entityUpdates;
   }
   
   public long entityRepeats(){
      return entityRepeats;
   }
   
   public long smallPackets(){
      return smallPackets;
   }
   
   public long smallBytes(){
      return smallBytes;
   }
   
   public long backlogSamples(){
      return backlogSamples;
   }
   
   public long backlogNonZero(){
      return backlogNonZero;
   }
   
   public long backlogMaxBytes(){
      return backlogMaxBytes;
   }
   
   public double averageBacklogBytes(){
      return backlogNonZero > 0 ? (double) backlogTotalBytes / backlogNonZero : 0;
   }
   
   public String particleRunHistogram(){
      StringBuilder out = new StringBuilder();
      for(int i = 0; i < particleRuns.length; i++){
         if(i > 0) out.append(", ");
         out.append(runBucketName(i)).append(": ").append(particleRuns[i]);
      }
      return out.toString();
   }
   
   public Map<String, long[]> particleSettings(){
      return particleSettings;
   }
   
   // ========== Derived values ==========
   public double perSecond(long total){
      return elapsedSeconds > 0 ? total / elapsedSeconds : 0;
   }
   
   public double packetsPerDataFlush(){
      return dataFlushes > 0 ? (double) packets() / dataFlushes : 0;
   }
   
   // Measured between the first and last chunk, so idle time doesn't dilute it
   public double chunksPerSecondWhileLoading(){
      if(chunksEncoded < 2 || lastChunkNanos <= firstChunkNanos) return 0;
      return (chunksEncoded - 1) / ((lastChunkNanos - firstChunkNanos) / 1.0e9);
   }
   
   public double averageWaitMillis(){
      return waitSamples > 0 ? waitTotalNanos / (double) waitSamples / 1.0e6 : 0;
   }
   
   public long flushDelaySamples(){
      return flushDelaySamples;
   }
   
   public double averageFlushDelayMillis(){
      return flushDelaySamples > 0 ? flushDelayTotalNanos / (double) flushDelaySamples / 1.0e6 : 0;
   }
   
   public double maxFlushDelayMillis(){
      return flushDelayMaxNanos / 1.0e6;
   }
   
   // The limit has to be one of the histogram's own bounds
   public long flushDelaysOfAtLeast(long millis){
      long count = 0;
      for(int i = 0; i < flushDelayBuckets.length; i++){
         if(i > 0 && ConnectionProbe.WAIT_BUCKET_MILLIS[i - 1] >= millis){
            count += flushDelayBuckets[i];
         }
      }
      return count;
   }
   
   public double maxWaitMillis(){
      return waitMaxNanos / 1.0e6;
   }
   
   public String waitHistogram(){
      StringBuilder out = new StringBuilder();
      for(int i = 0; i < waitBuckets.length; i++){
         if(i > 0) out.append(", ");
         out.append(waitBucketName(i)).append(": ").append(waitBuckets[i]);
      }
      return out.toString();
   }
   
   public List<PacketTypeTotals> packetTypes(boolean sortByBytes){
      List<PacketTypeTotals> types = new ArrayList<>();
      packetTypes.forEach((name, totals) -> types.add(new PacketTypeTotals(name, totals[0], totals[1])));
      types.sort(Comparator.comparingLong((PacketTypeTotals type) -> sortByBytes ? type.bytes() : type.count()).reversed());
      return types;
   }
   
   // ========== CSV ==========
   public void writeCsv(Path path, String label) throws IOException{
      Files.createDirectories(path.getParent());
      try(PrintWriter out = new PrintWriter(Files.newBufferedWriter(path))){
         out.println("section,name,value");
         out.println("run,label," + label);
         out.println("run,elapsed_seconds," + number(elapsedSeconds));
         out.println("run,connections," + connections);
         notes.forEach((name, value) -> out.println("scenario," + name + "," + value));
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
         out.println("flush_delay,samples," + flushDelaySamples);
         out.println("flush_delay,average_millis," + number(averageFlushDelayMillis()));
         out.println("flush_delay,max_millis," + number(maxFlushDelayMillis()));
         for(int i = 0; i < flushDelayBuckets.length; i++){
            out.println("flush_delay," + waitBucketName(i) + "," + flushDelayBuckets[i]);
         }
         out.println("chunks,encoded," + chunksEncoded);
         out.println("chunks,per_second_while_loading," + number(chunksPerSecondWhileLoading()));
         out.println("chunks,acks," + chunkAcks);
         out.println("chunks,last_desired_per_tick," + number(lastDesiredChunksPerTick));
         out.println("chunks,min_desired_per_tick," + number(minDesiredChunksPerTick));
         out.println("sends,flushed_alone_on_server_thread," + immediateSends);
         out.println("sends,from_other_threads," + offThreadSends);
         out.println("bundles,sent," + bundlesSent);
         out.println("bundles,directly_after_a_bundle," + bundlesAfterBundle);
         out.println("bundles,sub_packets," + bundleSubPackets);
         out.println("chunk_batch_window,chunk_bytes," + batchWindowChunkBytes);
         out.println("chunk_batch_window,other_packets," + batchWindowOtherPackets);
         out.println("chunk_batch_window,other_bytes," + batchWindowOtherBytes);
         out.println("particles,packets," + particlePackets);
         out.println("particles,bytes," + particleBytes);
         out.println("particles,packets_in_runs," + particlesInRuns);
         for(int i = 0; i < particleRuns.length; i++){
            out.println("particle_runs," + runBucketName(i) + "," + particleRuns[i]);
         }
         particleSettings.forEach((setting, totals) -> {
            out.println("particle_setting_players," + setting + "," + totals[0]);
            out.println("particle_setting_packets," + setting + "," + totals[1]);
            out.println("particle_setting_bytes," + setting + "," + totals[2]);
         });
         out.println("entity_updates,total," + entityUpdates);
         out.println("entity_updates,repeated_before_flush," + entityRepeats);
         out.println("small_packets,count," + smallPackets);
         out.println("small_packets,bytes," + smallBytes);
         out.println("backlog,tick_samples," + backlogSamples);
         out.println("backlog,samples_with_unsent_bytes," + backlogNonZero);
         out.println("backlog,average_bytes_when_unsent," + number(averageBacklogBytes()));
         out.println("backlog,max_bytes," + backlogMaxBytes);
         ParticleStats.Totals gate = ParticleStats.snapshot();
         out.println("particle_gate,dropped_for_setting," + gate.droppedForSetting());
         out.println("particle_gate,rewritten_for_setting," + gate.rewrittenForSetting());
         out.println("particle_gate,particles_spared," + gate.particlesSpared());
         out.println("particle_gate,shed_for_backlog," + gate.shedForBacklog());
         ContainerStats.Totals containers = ContainerStats.snapshot();
         out.println("containers,sent," + containers.containers());
         out.println("containers,packets_inside," + containers.packets());
         out.println("containers,bytes_before_compression," + containers.bytes());
         out.println("particle_runs,sent," + gate.runsSent());
         out.println("particle_runs,particle_packets_replaced," + gate.packetsInRuns());
         TickStats.Totals ticks = TickStats.snapshot();
         out.println("tick,count," + ticks.ticks());
         out.println("tick,average_millis," + number(ticks.averageMillis()));
         out.println("tick,max_millis," + number(ticks.maxMillis()));
         out.println("tick,packet_phase_average_millis," + number(ticks.packetPhaseAverageMillis()));
         out.println("tick,packet_phase_max_millis," + number(ticks.packetPhaseMaxMillis()));
         HoldStats.snapshot().forEach((id, totals) -> {
            out.println("hold," + id + "_holds," + totals.holds());
            out.println("hold," + id + "_flushes," + totals.flushes());
            out.println("hold," + id + "_average_millis," + number(totals.averageMillis()));
            out.println("hold," + id + "_max_millis," + number(totals.maxMillis()));
         });
         out.println("network_threads,made_by_pulsenet," + NetworkThreads.made());
         out.println("network_threads,serving_a_connection," + NetworkThreads.threadsInUse());
         out.println("network_threads,most_connections_on_one," + NetworkThreads.mostOnOneThread());
         MobVelocityStats.Totals velocity = MobVelocityStats.snapshot();
         out.println("mob_velocity,wanted," + velocity.wanted());
         out.println("mob_velocity,forced," + velocity.forced());
         out.println("mob_velocity,held_back," + velocity.heldBack());
         out.println("mob_pushes,kept_at_own_pace," + velocity.pushesPaced());
         for(int i = 0; i < velocity.bands().length; i++){
            out.println("mob_velocity_change," + MobVelocityStats.bandName(i) + "," + velocity.bands()[i]);
         }
         if(PacketSources.isEnabled()){
            PacketSources.Totals sources = PacketSources.snapshot();
            out.println("sources,sends_seen," + sources.sendsSeen());
            out.println("sources,stacks_read," + sources.samples());
            for(SourceReport.Entry chain : SourceReport.byChain(sources, this)){
               out.println("source_packets," + chain.name() + "," + chain.packets());
               out.println("source_estimated_bytes," + chain.name() + "," + chain.estimatedBytes());
               for(SourceReport.TypeShare type : chain.types()){
                  out.println("source_type_packets," + chain.name() + " | " + type.type() + "," + type.packets());
               }
            }
            for(String mod : SourceReport.mods(sources)){
               for(SourceReport.Entry classes : SourceReport.byClass(sources, this, mod)){
                  out.println("source_class_packets," + mod + " | " + classes.name() + "," + classes.packets());
               }
            }
         }
         for(Map.Entry<String, Long> type : immediateTypes()){
            out.println("sent_alone," + type.getKey() + "," + type.getValue());
         }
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
   
   private static String runBucketName(int bucket){
      int[] bounds = ConnectionProbe.RUN_BUCKET_MIN;
      if(bucket == bounds.length - 1) return bounds[bucket] + "+";
      int last = bounds[bucket + 1] - 1;
      return last == bounds[bucket] ? String.valueOf(bounds[bucket]) : bounds[bucket] + "-" + last;
   }
   
   private static String number(double value){
      return String.format(Locale.ROOT, "%.3f", value);
   }
}

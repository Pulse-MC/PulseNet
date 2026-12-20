package net.borisshoes.pulsenet.network.probe;

import net.borisshoes.pulsenet.network.protocol.ParticleRunPayload;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

public class SourceReport {
   
   public record TypeShare(String type, long packets, long estimatedBytes) {
   }
   
   public record Entry(String name, long packets, long estimatedBytes, List<TypeShare> types) {
   }
   
   private static final String PARTICLES = ConnectionProbe.typeName(ClientboundLevelParticlesPacket.class);
   private static final String PARTICLE_RUNS = ConnectionProbe.typeName(ParticleRunPayload.TYPE);
   
   public static List<Entry> byChain(PacketSources.Totals totals, ProbeSnapshot snapshot){
      return group(totals.rows(), snapshot, PacketSources.Row::chain);
   }
   
   public static List<Entry> byClass(PacketSources.Totals totals, ProbeSnapshot snapshot, String mod){
      List<PacketSources.Row> rows = new ArrayList<>();
      for(PacketSources.Row row : totals.rows()){
         if(row.chain().equals(mod) || row.chain().startsWith(mod + " > ")){
            rows.add(row);
         }
      }
      return group(rows, snapshot, PacketSources.Row::detail);
   }
   
   public static List<String> mods(PacketSources.Totals totals){
      List<String> mods = new ArrayList<>();
      for(PacketSources.Row row : totals.rows()){
         String chain = row.chain();
         int end = chain.indexOf(" > ");
         String first = end < 0 ? chain : chain.substring(0, end);
         if(!first.startsWith("minecraft:") && !first.startsWith("(") && !first.equals("unknown") && !mods.contains(first)){
            mods.add(first);
         }
      }
      return mods;
   }
   
   private static List<Entry> group(List<PacketSources.Row> rows, ProbeSnapshot snapshot, Function<PacketSources.Row, String> name){
      Map<String, Double> averageBytes = new HashMap<>();
      for(ProbeSnapshot.PacketTypeTotals type : snapshot.packetTypes(true)){
         if(type.count() > 0){
            averageBytes.put(type.name(), type.bytes() / (double) type.count());
         }
      }
      // Particle packets are counted when asked for, though some are never sent and some leave inside a run
      ParticleStats.Totals gate = ParticleStats.snapshot();
      long particlePackets = 0;
      long particleBytes = 0;
      for(ProbeSnapshot.PacketTypeTotals type : snapshot.packetTypes(true)){
         if(type.name().equals(PARTICLES) || type.name().equals(PARTICLE_RUNS)){
            particleBytes += type.bytes();
            if(type.name().equals(PARTICLES)) particlePackets += type.count();
         }
      }
      particlePackets += gate.packetsInRuns() + gate.droppedForSetting() + gate.shedForBacklog();
      if(particlePackets > 0){
         averageBytes.put(PARTICLES, particleBytes / (double) particlePackets);
      }
      Map<String, Map<String, long[]>> grouped = new LinkedHashMap<>();
      for(PacketSources.Row row : rows){
         long[] totals = grouped.computeIfAbsent(name.apply(row), k -> new LinkedHashMap<>()).computeIfAbsent(row.type(), k -> new long[2]);
         totals[0] += row.packets();
         totals[1] += Math.round(row.packets() * averageBytes.getOrDefault(row.type(), 0.0));
      }
      List<Entry> entries = new ArrayList<>();
      grouped.forEach((key, types) -> {
         List<TypeShare> shares = new ArrayList<>();
         long packets = 0;
         long bytes = 0;
         for(Map.Entry<String, long[]> type : types.entrySet()){
            shares.add(new TypeShare(type.getKey(), type.getValue()[0], type.getValue()[1]));
            packets += type.getValue()[0];
            bytes += type.getValue()[1];
         }
         shares.sort(Comparator.comparingLong(TypeShare::estimatedBytes).thenComparingLong(TypeShare::packets).reversed());
         entries.add(new Entry(key, packets, bytes, shares));
      });
      entries.sort(Comparator.comparingLong(Entry::estimatedBytes).thenComparingLong(Entry::packets).reversed());
      return entries;
   }
}

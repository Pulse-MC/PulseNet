package net.borisshoes.pulsenet.network.probe;

import net.minecraft.network.Connection;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Function;
import java.util.stream.Stream;

public class PacketSources {
   
   public interface ModLookup extends Function<String, @Nullable String> {
   }
   
   public enum Kind {
      TRANSPARENT,
      BRIDGE,
      VANILLA,
      VANILLA_ROOT,
      MIXIN,
      MOD
   }
   
   public record Step(Kind kind, @Nullable String owner, @Nullable String label, boolean relay) {
      static final Step TRANSPARENT = new Step(Kind.TRANSPARENT, null, null);
      static final Step BRIDGE = new Step(Kind.BRIDGE, null, null);
      
      public Step(Kind kind, @Nullable String owner, @Nullable String label){
         this(kind, owner, label, false);
      }
      
      public Step asRelay(){
         return new Step(kind, owner, label, true);
      }
   }
   
   public record Source(String chain, String detail) {
   }
   
   public record Row(String chain, String detail, String type, long packets) {
   }
   
   public record Totals(long sendsSeen, long samples, List<Row> rows) {
   }
   
   private record Key(String chain, String detail, Object type) {
   }
   
   public static final int DEFAULT_SAMPLES_PER_SECOND = 100;
   private static final int MAX_FRAMES = 96;
   private static final int MAX_KEYS = 4096;
   private static final int DETAIL_CLASSES = 3;
   private static final String OWN_PACKAGE = "net.borisshoes.pulsenet.";
   private static final String OWN_ID = "pulsenet";
   private static final Source UNKNOWN = new Source("unknown", "");
   
   private static final StackWalker WALKER = StackWalker.getInstance(Set.of(StackWalker.Option.RETAIN_CLASS_REFERENCE), 48);
   
   private static volatile boolean enabled;
   private static volatile int samplesPerSecond = DEFAULT_SAMPLES_PER_SECOND;
   private static volatile ModLookup lookup = name -> null;
   
   // Plain fields raced on purpose: a collision only moves a sample by a packet or two
   private static class Pace {
      volatile int stride = 1;
      // How many sends the next stack read stands for: the stride when the count towards it began
      int gap = 1;
      int untilSample = 1;
      long periodSends;
      int periodSamples;
      
      void restart(){
         stride = 1;
         gap = 1;
         untilSample = 1;
         periodSends = 0;
         periodSamples = 0;
      }
   }
   
   private static final List<Pace> paces = new CopyOnWriteArrayList<>();
   private static final ClassValue<Pace> PACE = new ClassValue<>() {
      @Override
      protected Pace computeValue(Class<?> type){
         Pace pace = new Pace();
         paces.add(pace);
         return pace;
      }
   };
   private static volatile long periodStartNanos = System.nanoTime();
   private static volatile int samplesPerType = DEFAULT_SAMPLES_PER_SECOND;
   
   private static final LongAdder sendsSeen = new LongAdder();
   private static final LongAdder samples = new LongAdder();
   private static final Map<Key, LongAdder> counts = new ConcurrentHashMap<>();
   
   private static final Map<String, String> modOfClassName = new ConcurrentHashMap<>();
   private static final ClassValue<ClassRules> RULES = new ClassValue<>() {
      @Override
      protected ClassRules computeValue(Class<?> type){
         return ClassRules.of(type);
      }
   };
   
   // ========== Switches ==========
   public static boolean isEnabled(){
      return enabled;
   }
   
   public static void setEnabled(boolean on){
      enabled = on;
   }
   
   public static void setSamplesPerSecond(int perSecond){
      samplesPerSecond = Math.max(1, perSecond);
   }
   
   public static void setLookup(ModLookup modLookup){
      lookup = modLookup;
      modOfClassName.clear();
   }
   
   // ========== Recording ==========
   // Only call while enabled
   public static void onSend(Packet<?> packet){
      Pace pace = PACE.get(packet.getClass());
      if(--pace.untilSample > 0) return;
      int weight = pace.gap;
      int next = pace.stride;
      pace.gap = next;
      pace.untilSample = next;
      pace.periodSends += weight;
      sendsSeen.add(weight);
      samples.increment();
      
      Source source;
      try{
         source = WALKER.walk(PacketSources::trace);
      }catch(Throwable e){
         // A failure while measuring must never reach the send
         source = UNKNOWN;
      }
      if(packet instanceof BundlePacket<?> bundle){
         for(Packet<?> inner : bundle.subPackets()){
            count(source, ConnectionProbe.typeKey(inner), weight);
         }
      }else{
         count(source, ConnectionProbe.typeKey(packet), weight);
      }
      paceSampling(pace);
   }
   
   private static void count(Source source, Object type, int weight){
      Key key = new Key(source.chain(), source.detail(), type);
      LongAdder adder = counts.get(key);
      if(adder == null){
         if(counts.size() >= MAX_KEYS){
            key = new Key("(other)", "", type);
         }
         adder = counts.computeIfAbsent(key, k -> new LongAdder());
      }
      adder.add(weight);
   }
   
   private static void paceSampling(Pace sampled){
      long now = System.nanoTime();
      long elapsed = now - periodStartNanos;
      if(elapsed < 1_000_000_000L){
         if(++sampled.periodSamples >= samplesPerType){
            sampled.periodSamples = 0;
            sampled.stride = Math.min(1_000_000, sampled.stride * 2);
         }
         return;
      }
      periodStartNanos = now;
      int inUse = 0;
      for(Pace pace : paces){
         if(pace.periodSends > 0) inUse++;
      }
      int share = Math.max(1, samplesPerSecond / Math.max(1, inUse));
      samplesPerType = share;
      double seconds = elapsed / 1.0e9;
      for(Pace pace : paces){
         pace.stride = (int) Math.max(1, Math.min(1_000_000, Math.ceil(pace.periodSends / seconds / share)));
         pace.periodSends = 0;
         pace.periodSamples = 0;
      }
   }
   
   // ========== Reading a stack ==========
   public static Source trace(Iterator<Step> steps){
      Tracer tracer = new Tracer();
      while(steps.hasNext() && !tracer.done){
         tracer.accept(steps.next());
      }
      return tracer.result();
   }
   
   private static Source trace(Stream<StackWalker.StackFrame> frames){
      Tracer tracer = new Tracer();
      Iterator<StackWalker.StackFrame> iterator = frames.iterator();
      for(int i = 0; i < MAX_FRAMES && iterator.hasNext() && !tracer.done; i++){
         StackWalker.StackFrame frame = iterator.next();
         Step step = stepOf(frame);
         boolean matters = step.kind() == Kind.MOD || step.kind() == Kind.MIXIN || (step.kind() == Kind.VANILLA && tracer.nothingYet);
         if(matters && isHandedAPacket(frame)){
            step = step.asRelay();
         }
         tracer.accept(step);
      }
      return tracer.result();
   }
   
   // A method handed the packet only relays it. Keeps Polymer from being named for every tracker packet
   private static boolean isHandedAPacket(StackWalker.StackFrame frame){
      for(Class<?> parameter : frame.getMethodType().parameterArray()){
         if(Packet.class.isAssignableFrom(parameter)) return true;
      }
      return false;
   }
   
   private static class Tracer {
      private final List<String> mods = new ArrayList<>(4);
      private final Map<String, List<String>> classesOf = new HashMap<>(4);
      private String vanilla;
      private String vanillaRelay;
      boolean nothingYet = true;
      private boolean throughBridge;
      boolean done;
      
      void accept(Step step){
         Kind kind = step.kind();
         if(kind == Kind.TRANSPARENT) return;
         if(kind == Kind.BRIDGE){
            throughBridge = true;
            return;
         }
         if(kind == Kind.VANILLA_ROOT){
            done = true;
            return;
         }
         if(kind == Kind.MIXIN && throughBridge){
            // A mixin reached through a MixinExtras bridge wraps the call that sent: not the sender
            throughBridge = false;
            return;
         }
         throughBridge = false;
         if(step.relay()){
            if(kind == Kind.VANILLA && nothingYet && vanillaRelay == null){
               vanillaRelay = step.label();
            }
            return;
         }
         if(kind == Kind.VANILLA){
            if(nothingYet){
               vanilla = step.label();
            }
         }else{
            String owner = step.owner();
            if(!mods.contains(owner)){
               mods.add(owner);
            }
            List<String> classes = classesOf.computeIfAbsent(owner, k -> new ArrayList<>(DETAIL_CLASSES));
            if(!classes.contains(step.label())){
               classes.add(step.label());
            }
         }
         nothingYet = false;
      }
      
      Source result(){
         if(nothingYet && vanillaRelay != null){
            vanilla = vanillaRelay;
         }
         if(mods.isEmpty()){
            return vanilla == null ? UNKNOWN : new Source("minecraft:" + vanilla, "");
         }
         StringBuilder chain = new StringBuilder();
         for(int i = mods.size() - 1; i >= 0; i--){
            if(!chain.isEmpty()) chain.append(" > ");
            chain.append(mods.get(i));
         }
         if(vanilla != null){
            chain.append(" > minecraft:").append(vanilla);
         }
         List<String> classes = classesOf.get(mods.getLast());
         StringBuilder detail = new StringBuilder();
         for(int i = Math.min(classes.size(), DETAIL_CLASSES) - 1; i >= 0; i--){
            if(!detail.isEmpty()) detail.append(" > ");
            detail.append(classes.get(i));
         }
         return new Source(chain.toString(), detail.toString());
      }
   }
   
   private static Step stepOf(StackWalker.StackFrame frame){
      ClassRules rules = RULES.get(frame.getDeclaringClass());
      if(rules.methods == null) return rules.always;
      // Asking a frame for its method name is the costly part of a walk, so only where it decides something
      Step step = rules.methods.get(frame.getMethodName());
      return step != null ? step : rules.always;
   }
   
   private static class ClassRules {
      final Step always;
      final @Nullable Map<String, Step> methods;
      
      private ClassRules(Step always, @Nullable Map<String, Step> methods){
         this.always = always;
         this.methods = methods;
      }
      
      static ClassRules of(Class<?> type){
         String name = type.getName();
         if(name.startsWith("net.minecraft.") || name.startsWith("com.mojang.")){
            return ofVanilla(type, name);
         }
         if(name.startsWith(OWN_PACKAGE)){
            return new ClassRules(name.startsWith(OWN_PACKAGE + "bench.") ? new Step(Kind.MOD, OWN_ID, simpleName(name)) : Step.TRANSPARENT, null);
         }
         if(name.startsWith("java.") || name.startsWith("jdk.") || name.startsWith("sun.") || name.startsWith("io.netty.")){
            return new ClassRules(Step.TRANSPARENT, null);
         }
         String mod = modOf(name);
         return new ClassRules(mod == null || isPlumbing(mod) ? Step.TRANSPARENT : new Step(Kind.MOD, mod, simpleName(name)), null);
      }
      
      private static ClassRules ofVanilla(Class<?> type, String name){
         boolean sendPath = Connection.class.isAssignableFrom(type);
         boolean listener = ServerCommonPacketListenerImpl.class.isAssignableFrom(type);
         Step ordinary = sendPath ? Step.TRANSPARENT
               : new Step(MinecraftServer.class.isAssignableFrom(type) ? Kind.VANILLA_ROOT : Kind.VANILLA, null, simpleName(name));
         Map<String, Step> methods = null;
         try{
            for(Method method : type.getDeclaredMethods()){
               Step step = null;
               MixinMerged merged = method.getAnnotation(MixinMerged.class);
               if(merged != null){
                  String mixin = merged.mixin();
                  String mod = mixin.startsWith(OWN_PACKAGE) ? OWN_ID : modOf(mixin);
                  step = mod == null || isPlumbing(mod) || mod.equals(OWN_ID) ? Step.TRANSPARENT : new Step(Kind.MIXIN, mod, simpleName(mixin));
               }else if(method.getName().startsWith("mixinextras$bridge$")){
                  step = Step.BRIDGE;
               }else if(listener && method.getName().equals("send")){
                  step = Step.TRANSPARENT;
               }
               if(step != null && step != ordinary){
                  if(methods == null) methods = new HashMap<>();
                  methods.putIfAbsent(method.getName(), step);
               }
            }
         }catch(Throwable e){
            // Methods cannot be listed when a signature names a type missing on this side
            methods = null;
         }
         return new ClassRules(ordinary, methods);
      }
   }
   
   private static boolean isPlumbing(String mod){
      return mod.equals("java") || mod.equals("fabricloader") || mod.equals("mixinextras") || mod.equals("fabric-api") || mod.startsWith("fabric-");
   }
   
   private static @Nullable String modOf(String className){
      String mod = modOfClassName.computeIfAbsent(className, name -> {
         String found = lookup.apply(name.replace('.', '/'));
         return found == null ? "" : found;
      });
      return mod.isEmpty() ? null : mod;
   }
   
   private static String simpleName(String className){
      int start = className.lastIndexOf('.') + 1;
      int end = className.indexOf('$', start);
      return end < 0 ? className.substring(start) : className.substring(start, end);
   }
   
   // ========== Reading the result ==========
   public static Totals snapshot(){
      List<Row> rows = new ArrayList<>(counts.size());
      counts.forEach((key, adder) -> rows.add(new Row(key.chain(), key.detail(), ConnectionProbe.typeName(key.type()), adder.sum())));
      rows.sort(Comparator.comparingLong(Row::packets).reversed().thenComparing(Row::chain).thenComparing(Row::type));
      return new Totals(sendsSeen.sum(), samples.sum(), rows);
   }
   
   public static void reset(){
      counts.clear();
      sendsSeen.reset();
      samples.reset();
      // The pace is kept: a new window is no reason to read every stack again
   }
   
   // For tests
   static void resetPace(){
      periodStartNanos = System.nanoTime();
      samplesPerType = samplesPerSecond;
      paces.forEach(Pace::restart);
   }
   
   // For tests
   static Step describe(Class<?> type, String method){
      ClassRules rules = RULES.get(type);
      Step step = rules.methods == null ? null : rules.methods.get(method);
      return step != null ? step : rules.always;
   }
}

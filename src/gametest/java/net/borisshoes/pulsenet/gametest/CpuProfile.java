package net.borisshoes.pulsenet.gametest;

import jdk.jfr.Recording;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordedFrame;
import jdk.jfr.consumer.RecordedStackTrace;
import jdk.jfr.consumer.RecordedThread;
import jdk.jfr.consumer.RecordingFile;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Samples every thread's stack with the JDK's own flight recorder and sorts the samples from the
 * server thread and the network threads by what they were doing, in milliseconds of work.
 * <p>
 * The recorder samples threads running Java code and threads inside a native call (a socket write,
 * say) on separate timers, and how often each really fires depends on the platform. Both are
 * measured rather than assumed: a thread that spins for the whole recording shows how often running
 * threads are sampled, and a thread that waits in a native call the whole time shows the other.
 * <p>
 * A sample is counted under the first thing its stack matches, reading from where the thread was
 * and outwards. It says where time went, not how many times something ran.
 */
final class CpuProfile {

   /** Milliseconds of work by category. Server and client share the network threads' names, so those are split by direction. */
   record Result(Map<String, Double> serverThread, Map<String, Double> sending, double receivingMillis, double javaPeriodMillis, double nativePeriodMillis) {
      double serverMillis(){
         return serverThread.values().stream().mapToDouble(Double::doubleValue).sum();
      }

      double sendingMillis(){
         return sending.values().stream().mapToDouble(Double::doubleValue).sum();
      }
   }

   static final List<String> SERVER_CATEGORIES = List.of("probe", "handing to the network thread", "rest of the send call", "everything else");
   static final List<String> SENDING_CATEGORIES = List.of("probe", "socket write", "compression", "encoding", "rest of the pipeline");

   private static final String SPINNER = "PulseNet profile calibration";
   // Where a thread sits while it has nothing to do
   private static final Set<String> IDLE = Set.of("park", "wait", "wait0", "poll", "poll0", "sleep", "sleep0", "sleepNanos0", "select", "doSelect", "yield", "yield0");

   /** A recording in progress. */
   static final class Session {
      private final Recording recording = new Recording();
      private final long startNanos = System.nanoTime();
      private volatile boolean spinning = true;

      private Session(){
         recording.enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(1));
         recording.enable("jdk.NativeMethodSample").withPeriod(Duration.ofMillis(1));
         Thread spinner = new Thread(() -> {
            long sink = 0;
            while(spinning){
               sink += System.nanoTime() & 1;
            }
            if(sink < 0) throw new IllegalStateException();
         }, SPINNER);
         spinner.setDaemon(true);
         recording.start();
         spinner.start();
      }

      Result finish(Path file){
         double elapsedMillis = (System.nanoTime() - startNanos) / 1.0e6;
         spinning = false;
         try(recording){
            recording.stop();
            recording.dump(file);
            return read(file, elapsedMillis);
         }catch(IOException e){
            throw new AssertionError("could not write or read the profile " + file, e);
         }
      }
   }

   private CpuProfile(){
   }

   static Session start(){
      return new Session();
   }

   private static Result read(Path file, double elapsedMillis) throws IOException{
      List<RecordedEvent> events = RecordingFile.readAllEvents(file);

      // How far apart the samples really were
      int spinnerSamples = 0;
      Map<String, Integer> nativeSamplesByThread = new HashMap<>();
      for(RecordedEvent event : events){
         String type = event.getEventType().getName();
         // The recording holds other kinds of event too, and only samples name a thread
         if(!type.equals("jdk.ExecutionSample") && !type.equals("jdk.NativeMethodSample")) continue;
         RecordedThread thread = event.getThread("sampledThread");
         if(thread == null) continue;
         if(type.equals("jdk.ExecutionSample") && SPINNER.equals(thread.getJavaName())) spinnerSamples++;
         if(type.equals("jdk.NativeMethodSample")) nativeSamplesByThread.merge(String.valueOf(thread.getJavaName()), 1, Integer::sum);
      }
      int mostNative = nativeSamplesByThread.values().stream().mapToInt(Integer::intValue).max().orElse(0);
      double javaPeriod = spinnerSamples == 0 ? Double.NaN : elapsedMillis / spinnerSamples;
      double nativePeriod = mostNative == 0 ? Double.NaN : elapsedMillis / mostNative;

      Map<String, Double> server = counters(SERVER_CATEGORIES);
      Map<String, Double> sending = counters(SENDING_CATEGORIES);
      double receiving = 0;
      for(RecordedEvent event : events){
         String type = event.getEventType().getName();
         boolean java = type.equals("jdk.ExecutionSample");
         if(!java && !type.equals("jdk.NativeMethodSample")) continue;
         RecordedThread thread = event.getThread("sampledThread");
         RecordedStackTrace stack = event.getStackTrace();
         if(thread == null || stack == null || stack.getFrames().isEmpty()) continue;
         String name = String.valueOf(thread.getJavaName());
         List<RecordedFrame> frames = stack.getFrames();
         if(isIdle(frames.getFirst().getMethod().getName())) continue;
         double millis = java ? javaPeriod : nativePeriod;

         if(name.equals("Server thread")){
            server.merge(serverCategory(frames), millis, Double::sum);
         }else if(name.startsWith("Netty ")){
            String category = networkCategory(frames);
            if(category == null){
               receiving += millis;
            }else{
               sending.merge(category, millis, Double::sum);
            }
         }
      }
      return new Result(server, sending, receiving, javaPeriod, nativePeriod);
   }

   private static String serverCategory(List<RecordedFrame> frames){
      boolean sending = false;
      for(RecordedFrame frame : frames){
         if(isSendCall(frame.getMethod().getType().getName())){
            sending = true;
            break;
         }
      }
      if(!sending) return "everything else";
      for(RecordedFrame frame : frames){
         String owner = frame.getMethod().getType().getName();
         if(isProbe(owner, frame.getMethod().getName())) return "probe";
         if(owner.startsWith("io.netty.") || owner.startsWith("sun.nio.") || owner.startsWith("java.nio.")) return "handing to the network thread";
         if(isSendCall(owner)) break;
      }
      return "rest of the send call";
   }

   /** Null for a sample of the receiving side, which in this JVM is the client. */
   private static String networkCategory(List<RecordedFrame> frames){
      // Decide the direction first, from the outermost pipeline call on the stack
      boolean inbound = false;
      for(int i = frames.size() - 1; i >= 0; i--){
         String method = frames.get(i).getMethod().getName();
         String owner = frames.get(i).getMethod().getType().getName();
         if(!owner.startsWith("io.netty.channel.")) continue;
         if(method.equals("fireChannelRead") || method.equals("channelRead") || method.equals("read") || method.equals("fireChannelReadComplete")){
            inbound = true;
            break;
         }
         if(method.startsWith("write") || method.startsWith("flush") || method.startsWith("invokeWrite") || method.startsWith("invokeFlush")) break;
      }
      if(inbound) return null;

      // The probe's handlers sit in the pipeline, so everything further down it runs "inside" them. That is
      // the pipeline's time, not the probe's: once a sample has passed through Netty's own handler plumbing
      // on the way out from where the thread was, a probe frame further out no longer claims it
      boolean pastPlumbing = false;
      for(RecordedFrame frame : frames){
         String owner = frame.getMethod().getType().getName();
         String method = frame.getMethod().getName();
         if(isProbe(owner, method)){
            if(pastPlumbing) continue;
            return "probe";
         }
         if(isSocketWrite(owner, method)) return "socket write";
         if(owner.startsWith("io.netty.channel.")) pastPlumbing = true;
         // Krypton compresses with its own native library
         if(owner.startsWith("java.util.zip.") || owner.equals("net.minecraft.network.CompressionEncoder") || owner.contains("compress")) return "compression";
         if(owner.equals("net.minecraft.network.PacketEncoder") || owner.startsWith("net.minecraft.network.protocol.") || owner.startsWith("net.minecraft.network.codec.")){
            return "encoding";
         }
      }
      return "rest of the pipeline";
   }

   private static boolean isIdle(String topMethod){
      // epollWait and its variants are where a Linux network thread waits
      return IDLE.contains(topMethod) || topMethod.startsWith("epollWait") || topMethod.startsWith("epollBusyWait");
   }

   /** NIO writes through the JDK's socket classes, and the epoll transport through Netty's own native ones. */
   private static boolean isSocketWrite(String owner, String method){
      boolean writes = method.startsWith("write") || method.startsWith("send");
      return writes && (owner.startsWith("sun.nio.ch.") || owner.startsWith("io.netty.channel.unix.") || owner.startsWith("io.netty.channel.epoll.Native"));
   }

   private static boolean isSendCall(String owner){
      return owner.equals("net.minecraft.server.network.ServerCommonPacketListenerImpl") || owner.equals("net.minecraft.network.Connection");
   }

   private static boolean isProbe(String owner, String method){
      return owner.startsWith("net.borisshoes.pulsenet.") || method.contains("pulsenet$");
   }

   private static Map<String, Double> counters(List<String> categories){
      Map<String, Double> counters = new LinkedHashMap<>();
      categories.forEach(category -> counters.put(category, 0.0));
      return counters;
   }
}

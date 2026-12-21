package net.borisshoes.pulsenet.gametest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * The dedicated server will not start without an agreed {@code eula.txt} in the run folder. Loom
 * writes one before the game starts (the {@code eula} option in {@code build.gradle}). On the first
 * launch after {@code build.gradle} has been edited, and so far only then, the file is there when
 * the game launches and gone by the time the first test runs. What removes it has not been found.
 * Left alone that looks like a ten second hang and a crash, so this says what happened instead.
 * Running the task again has always worked.
 */
final class ServerStart {
   
   private ServerStart(){
   }
   
   /**
    * The server properties every test starts from: only the port, when {@code -PtestPort} asked for one.
    */
   static Properties properties(){
      Properties properties = new Properties();
      String port = System.getProperty("pulsenet.test.port");
      if(port != null) properties.setProperty("server-port", port);
      return properties;
   }
   
   /**
    * Fails straight away, saying what was found, if the server is about to refuse to start.
    */
   static void checkEula(){
      Path eula = Path.of("eula.txt");
      String found = "missing";
      // A file that something else still has open reads fine a moment later
      for(int attempt = 0; attempt < 20; attempt++){
         try{
            found = Files.readString(eula);
            if(found.contains("eula=true")) return;
         }catch(IOException e){
            found = "unreadable (" + e + ")";
         }
         try{
            Thread.sleep(100);
         }catch(InterruptedException e){
            Thread.currentThread().interrupt();
            break;
         }
      }
      throw new AssertionError("eula.txt in " + eula.toAbsolutePath().getParent() + " was " + found.strip()
            + ", so the test server would not start. Run the task again; Loom rewrites the file each time.");
   }
}

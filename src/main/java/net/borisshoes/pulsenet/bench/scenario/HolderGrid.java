package net.borisshoes.pulsenet.bench.scenario;

import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.attachment.ChunkAttachment;
import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import net.borisshoes.pulsenet.bench.BenchContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

class HolderGrid {
   
   private static final Item[] ITEMS = {Items.DIAMOND, Items.AMETHYST_SHARD, Items.ENDER_EYE};
   private static final double SPACING = 1.5;
   
   private final List<ItemDisplayElement> animated = new ArrayList<>();
   private final int holders;
   
   HolderGrid(BenchContext context, BlockPos feet, int side){
      // Attachments belong to chunks, and a chunk that unloads takes its holders with it
      context.forceChunksAround(feet, (int) (side * SPACING / 2) + 2);
      Vec3 corner = Vec3.atBottomCenterOf(feet).add(-(side - 1) * SPACING / 2, 0.5, 3);
      for(int x = 0; x < side; x++){
         for(int z = 0; z < side; z++){
            ElementHolder holder = context.track(new ElementHolder());
            boolean spins = (x + z) % 2 == 0;
            for(int i = 0; i < ITEMS.length; i++){
               ItemDisplayElement element = new ItemDisplayElement(ITEMS[i]);
               element.setTranslation(new Vector3f(0, i * 0.4f, 0));
               element.setScale(new Vector3f(0.4f, 0.4f, 0.4f));
               element.setInterpolationDuration(1);
               holder.addElement(element);
               if(spins) animated.add(element);
            }
            ChunkAttachment.ofTicking(holder, context.level(), corner.add(x * SPACING, 0, z * SPACING));
         }
      }
      this.holders = side * side;
   }
   
   int holders(){
      return holders;
   }
   
   int animatedElements(){
      return animated.size();
   }
   
   void animate(int tick){
      Quaternionf rotation = new Quaternionf().rotateY(tick * 0.15f);
      for(ItemDisplayElement element : animated){
         element.setLeftRotation(rotation);
         element.startInterpolation();
      }
   }
}

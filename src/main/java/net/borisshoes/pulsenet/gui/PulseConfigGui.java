package net.borisshoes.pulsenet.gui;

import eu.pb4.sgui.api.ClickType;
import eu.pb4.sgui.api.elements.GuiElementBuilder;
import eu.pb4.sgui.api.gui.AnvilInputGui;
import eu.pb4.sgui.api.gui.SimpleGui;
import net.borisshoes.borislib.BorisLib;
import net.borisshoes.borislib.config.ConfigValue;
import net.borisshoes.borislib.config.values.BooleanConfigValue;
import net.borisshoes.borislib.gui.GraphicalItem;
import net.borisshoes.borislib.gui.GuiHelper;
import net.borisshoes.borislib.utils.TextUtils;
import net.borisshoes.pulsenet.PulseConfig;
import net.borisshoes.pulsenet.feature.Feature;
import net.borisshoes.pulsenet.feature.Features;
import net.borisshoes.pulsenet.feature.Preset;
import net.borisshoes.pulsenet.network.protocol.PulseProtocol;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import xyz.nucleoid.server.translations.api.Localization;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static net.borisshoes.pulsenet.PulseNet.*;

public class PulseConfigGui extends SimpleGui {
   
   public static final int COLOR = 0xA81C2B;
   private static final int ON_COLOR = 0x55FF55;
   private static final int OFF_COLOR = 0x777777;
   private static final int ASIDE_COLOR = 0xFFAA00;
   private static final int[] PRESET_SLOTS = {0, 1, 2};
   private static final int[] FEATURE_SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25};
   private static final int[] SWITCH_SLOTS = {28, 29, 30, 31, 32, 33, 34};
   private static final int[] VALUE_SLOTS = {37, 38, 39, 40, 41, 42, 43};
   private static final int LORE_WIDTH = 40;
   
   public static GraphicalItem.GraphicElement ICON;
   
   // Not a static initializer: BorisLib registers items when it loads, which the unit tests cannot do
   public static void registerIcon(){
      ICON = BorisLib.registerGraphicItem(new GraphicalItem.GraphicElement(pulseId("icon"), Items.REDSTONE_BLOCK, false));
   }
   
   public PulseConfigGui(ServerPlayer player){
      super(MenuType.GENERIC_9x6, player, false);
      setTitle(Component.translatable("gui.pulsenet.title"));
      build();
   }
   
   @SuppressWarnings("rawtypes")
   private void build(){
      GuiHelper.outlineGUI(this, COLOR, Component.empty());
      
      Preset current = Preset.current(Features.all());
      for(int i = 0; i < Preset.values().length; i++){
         setSlot(PRESET_SLOTS[i], presetButton(Preset.values()[i], current));
      }
      
      List<Feature> features = Features.all();
      for(int i = 0; i < features.size() && i < FEATURE_SLOTS.length; i++){
         setSlot(FEATURE_SLOTS[i], featureButton(features.get(i)));
      }
      
      int switches = 0, values = 0;
      for(ConfigValue value : CONFIG.values){
         if(isFeatureSetting(value)) continue;
         if(value instanceof BooleanConfigValue){
            if(switches < SWITCH_SLOTS.length) setSlot(SWITCH_SLOTS[switches++], settingButton(value));
         }else if(values < VALUE_SLOTS.length){
            setSlot(VALUE_SLOTS[values++], settingButton(value));
         }
      }
      
      String version = FabricLoader.getInstance().getModContainer(MOD_ID).map(container -> container.getMetadata().getVersion().getFriendlyString()).orElse("?");
      Component preset = current == null ? Component.translatable("gui.pulsenet.preset_custom") : Component.translatable("gui.pulsenet.preset_now", name(current.id()));
      setSlot(4, GuiElementBuilder.from(GraphicalItem.with(ICON)).hideDefaultTooltip().splitLines(false)
            .setName(Component.translatable("gui.pulsenet.info", version).withColor(COLOR))
            .addLoreLine(TextUtils.removeItalics(preset.copy().withStyle(ChatFormatting.GRAY)))
            .addLoreLine(TextUtils.removeItalics(Component.translatable("gui.pulsenet.clients", PulseProtocol.playersWithPulseNet(player.level().getServer()).size()).withStyle(ChatFormatting.GRAY))));
      setSlot(45, GuiElementBuilder.from(GraphicalItem.withColor(GraphicalItem.ARROW_LEFT, COLOR)).hideDefaultTooltip().splitLines(false)
            .setName(Component.translatable("gui.pulsenet.close").withStyle(ChatFormatting.RED))
            .setCallback(clickType -> close()));
      setSlot(53, GuiElementBuilder.from(GraphicalItem.withColor(GraphicalItem.REFRESH, COLOR)).hideDefaultTooltip().splitLines(false)
            .setName(Component.translatable("gui.pulsenet.reload").withColor(COLOR))
            .addLoreLine(clickLine("gui.borislib.click", "gui.pulsenet.reload_action"))
            .setCallback(clickType -> {
               if(!allowed("reload")) return;
               CONFIG.read();
               CONFIG.save();
               build();
            }));
   }
   
   // ========== Presets ==========
   
   private GuiElementBuilder presetButton(Preset preset, Preset current){
      ItemStack icon = switch(preset){
         case ALL_DISABLED -> GraphicalItem.with(GraphicalItem.CANCEL);
         case MINIMAL_IMPACT -> new ItemStack(Items.FEATHER);
         case MAX_PERFORMANCE -> new ItemStack(Items.NETHER_STAR);
      };
      icon.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, preset == current);
      GuiElementBuilder element = GuiElementBuilder.from(icon).hideDefaultTooltip().splitLines(false);
      element.setName(title(preset.id(), COLOR));
      addWrapped(element, "gui.pulsenet.desc." + preset.id(), ChatFormatting.GRAY);
      element.addLoreLine(Component.empty());
      if(preset == current){
         element.addLoreLine(TextUtils.removeItalics(Component.translatable("gui.pulsenet.preset_loaded").withStyle(ChatFormatting.GREEN)));
      }else if(allowed("preset")){
         element.addLoreLine(clickLine("gui.borislib.click", "gui.pulsenet.preset_load"));
         element.setCallback(clickType -> {
            PulseConfig.load(preset);
            build();
         });
      }else{
         element.addLoreLine(noPermission());
      }
      return element;
   }
   
   // ========== Features ==========
   
   private GuiElementBuilder featureButton(Feature feature){
      Feature.State state = feature.state();
      boolean steppedAside = state.givesWayTo() != null || state.needs() != null;
      int color = state.active() ? ON_COLOR : steppedAside ? ASIDE_COLOR : OFF_COLOR;
      GuiElementBuilder element = GuiElementBuilder.from(GraphicalItem.withColor(GraphicalItem.ORB, color)).hideDefaultTooltip().splitLines(false);
      element.setName(title(feature.id(), color));
      addWrapped(element, "gui.pulsenet.desc." + feature.id(), ChatFormatting.GRAY);
      element.addLoreLine(Component.empty());
      
      Component status;
      if(state.givesWayTo() != null){
         status = Component.translatable("gui.pulsenet.feature.gives_way", state.givesWayTo());
      }else if(state.needs() != null){
         status = Component.translatable("gui.pulsenet.feature.needs", name(state.needs()));
      }else if(state.active()){
         status = Component.translatable(feature.mode() == Feature.Mode.ON ? "gui.pulsenet.feature.forced" : "gui.pulsenet.feature.on");
      }else{
         status = Component.translatable("gui.pulsenet.feature.off");
      }
      element.addLoreLine(TextUtils.removeItalics(status.copy().withColor(color)));
      boolean invisible = feature.impact() == Feature.Impact.INVISIBLE;
      element.addLoreLine(TextUtils.removeItalics(Component.translatable(invisible ? "gui.pulsenet.impact.invisible" : "gui.pulsenet.impact.slight").withStyle(invisible ? ChatFormatting.DARK_GRAY : ChatFormatting.YELLOW)));
      element.addLoreLine(Component.empty());
      
      if(!allowed(setNode(feature.id()))){
         element.addLoreLine(noPermission());
         return element;
      }
      boolean off = feature.mode() == Feature.Mode.OFF;
      element.addLoreLine(clickLine("gui.borislib.click", off ? "gui.pulsenet.feature.turn_on" : "gui.pulsenet.feature.turn_off"));
      if(!feature.givesWayTo().isEmpty() && feature.mode() != Feature.Mode.ON){
         element.addLoreLine(clickLine("gui.borislib.right_click", "gui.pulsenet.feature.force_on"));
      }
      element.setCallback(clickType -> {
         boolean force = clickType == ClickType.MOUSE_RIGHT && !feature.givesWayTo().isEmpty();
         set(feature.id(), force ? Feature.Mode.ON : off ? Feature.Mode.AUTO : Feature.Mode.OFF);
      });
      return element;
   }
   
   // ========== Other settings ==========
   
   @SuppressWarnings("rawtypes")
   private GuiElementBuilder settingButton(ConfigValue value){
      boolean flag = value instanceof BooleanConfigValue;
      boolean on = flag && Boolean.parseBoolean(value.getValueString());
      ItemStack icon = flag ? GraphicalItem.withColor(GraphicalItem.ORB, on ? ON_COLOR : OFF_COLOR) : new ItemStack(Items.PAPER);
      GuiElementBuilder element = GuiElementBuilder.from(icon).hideDefaultTooltip().splitLines(false);
      element.setName(title(value.getName(), flag ? (on ? ON_COLOR : OFF_COLOR) : COLOR));
      addWrapped(element, "gui.pulsenet.desc." + value.getName(), ChatFormatting.GRAY);
      element.addLoreLine(Component.empty());
      element.addLoreLine(TextUtils.removeItalics(Component.translatable("gui.pulsenet.current", display(value.getValueString())).withStyle(ChatFormatting.WHITE)));
      element.addLoreLine(TextUtils.removeItalics(Component.translatable("gui.pulsenet.default", display(value.getDefaultValueString())).withStyle(ChatFormatting.DARK_GRAY)));
      element.addLoreLine(Component.empty());
      
      if(!allowed(setNode(value.getName()))){
         element.addLoreLine(noPermission());
         return element;
      }
      element.addLoreLine(clickLine("gui.borislib.click", flag ? "gui.pulsenet.setting.toggle" : "gui.pulsenet.setting.change"));
      element.addLoreLine(clickLine("gui.borislib.right_click", "gui.pulsenet.setting.reset"));
      element.setCallback(clickType -> {
         if(clickType == ClickType.MOUSE_RIGHT){
            value.resetValue();
            CONFIG.save();
            build();
         }else if(flag){
            set(value.getName(), !on);
         }else{
            new ValueInput(this, value).open();
         }
      });
      return element;
   }
   
   private static boolean isFeatureSetting(ConfigValue<?> value){
      return Features.all().stream().anyMatch(feature -> feature.id().equals(value.getName()));
   }
   
   private static String display(String value){
      return value.isEmpty() || value.equals("[]") ? "-" : value;
   }
   
   // ========== Shared ==========
   
   @SuppressWarnings({"rawtypes", "unchecked"})
   private void set(String name, Object newValue){
      for(ConfigValue value : CONFIG.values){
         if(value.getName().equals(name)){
            value.setValue(newValue);
         }
      }
      CONFIG.save();
      build();
   }
   
   // The same nodes the /pulse commands ask for, so the GUI opens no door the commands keep shut
   private boolean allowed(String node){
      return PermissionPredicates.require(pulseId(node), PermissionLevel.GAMEMASTERS).test(player.createCommandSourceStack());
   }
   
   private static String setNode(String settingName){
      return "config." + settingName.toLowerCase(Locale.ROOT) + ".set";
   }
   
   private static MutableComponent name(String id){
      return Component.translatable("gui.pulsenet.name." + id);
   }
   
   private static Component title(String id, int color){
      return Component.translatable("gui.pulsenet.titled", name(id).withColor(color), id).withStyle(ChatFormatting.DARK_GRAY);
   }
   
   private static Component noPermission(){
      return TextUtils.removeItalics(Component.translatable("gui.pulsenet.no_permission").withStyle(ChatFormatting.RED));
   }
   
   private static Component clickLine(String clickKey, String actionKey){
      return TextUtils.removeItalics(Component.translatable("text.borislib.two_elements",
            Component.translatable(clickKey).withStyle(ChatFormatting.AQUA),
            Component.translatable(actionKey).withStyle(ChatFormatting.BLUE)));
   }
   
   // Tooltips do not wrap by themselves, so the text is translated here and broken into lines
   private void addWrapped(GuiElementBuilder element, String key, ChatFormatting style){
      String text = Localization.raw(key, player);
      if(text == null) text = Component.translatable(key).getString();
      for(String line : wrap(text, LORE_WIDTH)){
         element.addLoreLine(TextUtils.removeItalics(Component.literal(line).withStyle(style)));
      }
   }
   
   public static List<String> wrap(String text, int width){
      List<String> lines = new ArrayList<>();
      StringBuilder line = new StringBuilder();
      for(String word : text.split(" ")){
         if(!line.isEmpty() && line.length() + 1 + word.length() > width){
            lines.add(line.toString());
            line.setLength(0);
         }
         if(!line.isEmpty()) line.append(' ');
         line.append(word);
      }
      if(!line.isEmpty()) lines.add(line.toString());
      return lines;
   }
   
   // ========== Typing a value ==========
   
   @SuppressWarnings("rawtypes")
   private static class ValueInput extends AnvilInputGui {
      private final PulseConfigGui parent;
      private final ConfigValue value;
      private boolean done = false;
      
      ValueInput(PulseConfigGui parent, ConfigValue value){
         super(parent.getPlayer(), false);
         this.parent = parent;
         this.value = value;
         setTitle(name(value.getName()));
         setDefaultInputValue(value.getValueString());
         update();
      }
      
      @Override
      public void onInput(String input){
         update();
      }
      
      private Object parsed(){
         try{
            return value.getFromString(getInput() == null ? "" : getInput().trim());
         }catch(Exception e){
            return null;
         }
      }
      
      private void update(){
         Object parsed = parsed();
         if(parsed == null){
            setSlot(2, GuiElementBuilder.from(new ItemStack(Items.BARRIER)).hideDefaultTooltip().splitLines(false)
                  .setName(Component.translatable("gui.pulsenet.setting.invalid").withStyle(ChatFormatting.RED)));
            return;
         }
         setSlot(2, GuiElementBuilder.from(GraphicalItem.with(GraphicalItem.CONFIRM)).hideDefaultTooltip().splitLines(false)
               .setName(Component.literal(display(String.valueOf(parsed))).withStyle(ChatFormatting.GREEN))
               .addLoreLine(clickLine("gui.borislib.click", "gui.pulsenet.setting.confirm"))
               .setCallback(clickType -> {
                  done = true;
                  parent.set(value.getName(), parsed);
                  parent.open();
               }));
      }
      
      @Override
      public void afterRemoval(){
         super.afterRemoval();
         if(!done && !reOpen) parent.open();
      }
   }
}

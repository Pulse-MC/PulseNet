package net.borisshoes.pulsenet.gui;

import eu.pb4.sgui.api.ClickType;
import eu.pb4.sgui.api.elements.GuiElementBuilder;
import eu.pb4.sgui.api.gui.AnvilInputGui;
import eu.pb4.sgui.api.gui.SimpleGui;
import net.borisshoes.borislib.config.ConfigValue;
import net.borisshoes.borislib.config.values.BooleanConfigValue;
import net.borisshoes.borislib.gui.GraphicalItem;
import net.borisshoes.borislib.gui.GuiHelper;
import net.borisshoes.borislib.utils.TextUtils;
import net.borisshoes.pulsenet.PulseConfig;
import net.borisshoes.pulsenet.feature.Feature;
import net.borisshoes.pulsenet.feature.Features;
import net.borisshoes.pulsenet.feature.Preset;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import xyz.nucleoid.server.translations.api.Localization;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static net.borisshoes.pulsenet.PulseNet.CONFIG;
import static net.borisshoes.pulsenet.PulseNet.MOD_ID;
import static net.borisshoes.pulsenet.PulseNet.pulseId;

public class PulseConfigGui extends SimpleGui {
   
   public static final int COLOR = 0xE83A5C;
   private static final int ON_COLOR = 0x55FF55;
   private static final int OFF_COLOR = 0x777777;
   private static final int ASIDE_COLOR = 0xFFAA00;
   private static final int[] PRESET_SLOTS = {10, 11, 12};
   private static final int[] FEATURE_SLOTS = {19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34};
   private static final int[] SETTING_SLOTS = {14, 15, 16, 37, 38, 39, 40, 41, 42, 43};
   private static final int LORE_WIDTH = 46;
   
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
      
      int slot = 0;
      for(ConfigValue value : CONFIG.values){
         if(isFeatureSetting(value) || slot >= SETTING_SLOTS.length) continue;
         setSlot(SETTING_SLOTS[slot++], settingButton(value));
      }
      
      String version = FabricLoader.getInstance().getModContainer(MOD_ID).map(container -> container.getMetadata().getVersion().getFriendlyString()).orElse("?");
      setSlot(4, GuiElementBuilder.from(new ItemStack(Items.HEART_OF_THE_SEA)).hideDefaultTooltip().splitLines(false)
            .setName(Component.translatable("gui.pulsenet.info", version).withColor(COLOR))
            .addLoreLine(TextUtils.removeItalics(Component.translatable(current == null ? "gui.pulsenet.preset_custom" : "gui.pulsenet.preset_current", current == null ? "" : current.id()).withStyle(ChatFormatting.GRAY))));
      setSlot(45, GuiElementBuilder.from(GraphicalItem.with(GraphicalItem.CANCEL)).hideDefaultTooltip().splitLines(false)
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
      GuiElementBuilder element = GuiElementBuilder.from(icon).hideDefaultTooltip().splitLines(false);
      element.setName(Component.translatable("gui.pulsenet.preset", preset.id()).withColor(COLOR));
      addWrapped(element, "gui.pulsenet.preset." + preset.id(), ChatFormatting.GRAY);
      element.addLoreLine(Component.empty());
      if(preset == current){
         element.addLoreLine(TextUtils.removeItalics(Component.translatable("gui.pulsenet.preset_loaded").withStyle(ChatFormatting.GREEN)));
         element.glow();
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
      element.setName(Component.literal(feature.id()).withColor(color));
      
      Component status;
      if(state.givesWayTo() != null){
         status = Component.translatable("gui.pulsenet.feature.gives_way", state.givesWayTo());
      }else if(state.needs() != null){
         status = Component.translatable("gui.pulsenet.feature.needs", state.needs());
      }else{
         status = Component.translatable(state.active() ? "gui.pulsenet.feature.on" : "gui.pulsenet.feature.off");
      }
      element.addLoreLine(TextUtils.removeItalics(status.copy().withColor(color)));
      element.addLoreLine(TextUtils.removeItalics(Component.translatable("gui.pulsenet.value", feature.mode().getSerializedName()).withStyle(ChatFormatting.DARK_GRAY)));
      element.addLoreLine(TextUtils.removeItalics(Component.translatable("gui.pulsenet.feature.preset", Preset.of(feature).id()).withStyle(ChatFormatting.DARK_GRAY)));
      element.addLoreLine(Component.empty());
      addWrapped(element, ConfigValue.getTranslation(feature.id(), MOD_ID, "comment"), ChatFormatting.GRAY);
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
      element.setName(Component.literal(value.getName()).withColor(flag ? (on ? ON_COLOR : OFF_COLOR) : COLOR));
      element.addLoreLine(TextUtils.removeItalics(Component.translatable("gui.pulsenet.value", display(value.getValueString())).withStyle(ChatFormatting.WHITE)));
      element.addLoreLine(TextUtils.removeItalics(Component.translatable("gui.pulsenet.default", display(value.getDefaultValueString())).withStyle(ChatFormatting.DARK_GRAY)));
      element.addLoreLine(Component.empty());
      addWrapped(element, value.getComment(MOD_ID), ChatFormatting.GRAY);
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
         setTitle(Component.literal(value.getName()));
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
               .setName(Component.translatable("gui.pulsenet.value", String.valueOf(parsed)).withStyle(ChatFormatting.GREEN))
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

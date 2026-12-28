package com.example.farming;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.equipment.ArmorMaterials;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;

public class FarmingMod implements ModInitializer {
    public static final String MOD_ID = "skynilla_farming";

    public static final Item[][] TOOLS = new Item[Crop.values().length][3];
    public static final Item[][] ARMOR = new Item[3][4];
    public static final String[][] ARMOR_IDS = {
            {"villager_wreath", "villager_tunic", "villager_overalls", "villager_boots"},
            {"harvester_tiara", "harvester_chestplate", "harvester_leggings", "harvester_greaves"},
            {"divine_crown", "divine_plastron", "divine_cuisses", "divine_solleret"}
    };
    private static final String[][] ARMOR_NAMES = {
            {"Villager's Wreath", "Villager's Tunic", "Villager's Overalls", "Villager's Boots"},
            {"Harvester's Tiara", "Harvester's Chestplate", "Harvester's Leggings", "Harvester's Greaves"},
            {"Divine Crown", "Divine Plastron", "Divine Cuisses", "Divine Solleret"}
    };
    public static Item HEAVEN_SENT;
    public static Item VEGETABLE_BRACELET;
    public static Item HEAVENS_HUNTER;
    public static Item GODGRAIN;
    public static Item ENCHANTED_CACTUS;
    public static Item COMPACTOR;

    public static final ResourceKey<Enchantment> HARVESTING = enchantment("hyperion", "harvesting");
    public static final ResourceKey<Enchantment> BLESSING = enchantment(MOD_ID, "blessing");

    private static final List<Item> ALL = new ArrayList<>();
    private static final List<Entity> NEW_TRADERS = new ArrayList<>();
    private static AttachmentType<Boolean> rolled;

    private static ResourceKey<Enchantment> enchantment(String namespace, String path) {
        return ResourceKey.create(Registries.ENCHANTMENT, Identifier.fromNamespaceAndPath(namespace, path));
    }

    private static Component line(String text, ChatFormatting color) {
        return Component.literal(text).withStyle(style -> style.withColor(color).withItalic(false));
    }

    private static Item register(String id, Function<Item.Properties, Item> factory, Item.Properties properties,
                                 String name, ChatFormatting color, Component... lore) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(MOD_ID, id));
        properties.setId(key).component(DataComponents.CUSTOM_NAME, line(name, color));
        if (lore.length > 0) properties.component(DataComponents.LORE, new ItemLore(List.of(lore)));
        Item item = Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties));
        ALL.add(item);
        return item;
    }

    public static boolean isEnchantedCrop(ItemStack stack) {
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        if (id.equals("hyperion:enchanted_beetroot")) return true;
        for (Crop crop : Crop.values()) {
            if (crop.enchanted.equals(id)) return true;
        }
        return false;
    }

    /** 0 villager, 1 harvester, 2 divine, or -1 if not farming armor. */
    public static int armorStage(ItemStack stack) {
        for (int stage = 0; stage < 3; stage++) {
            for (Item piece : ARMOR[stage]) {
                if (stack.is(piece)) return stage;
            }
        }
        return -1;
    }

    public static int armorFortune(ItemStack stack) {
        return (armorStage(stack) + 1) * 25;
    }

    @Override
    public void onInitialize() {
        for (Crop crop : Crop.values()) {
            for (int stage = 0; stage < 3; stage++) {
                ChatFormatting color = stage == 0 ? ChatFormatting.GRAY : stage == 1 ? ChatFormatting.DARK_PURPLE
                        : ChatFormatting.LIGHT_PURPLE;
                int tier = new int[] {1, 10, 20}[stage];
                TOOLS[crop.ordinal()][stage] = register(crop.id + "_tool_" + stage, Item::new,
                        new Item.Properties().hoe(ToolMaterial.IRON, 0.0f, -2.0f).fireResistant()
                                .component(DataComponents.UNBREAKABLE, Unit.INSTANCE),
                        crop.toolName(stage) + " " + Tools.roman(tier), color,
                        line("Harvest crops to level it up.", ChatFormatting.GRAY));
            }
        }
        ArmorType[] types = {ArmorType.HELMET, ArmorType.CHESTPLATE, ArmorType.LEGGINGS, ArmorType.BOOTS};
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        String[] sets = {"villager", "harvester", "divine"};
        String[] rarity = {"COMMON", "EPIC", "MYTHIC"};
        ChatFormatting[] colors = {ChatFormatting.GRAY, ChatFormatting.DARK_PURPLE, ChatFormatting.LIGHT_PURPLE};
        for (int stage = 0; stage < 3; stage++) {
            for (int piece = 0; piece < 4; piece++) {
                Equippable look = Equippable.builder(slots[piece]).setAsset(ResourceKey.create(EquipmentAssets.ROOT_ID,
                        Identifier.fromNamespaceAndPath(MOD_ID, sets[stage]))).build();
                ARMOR[stage][piece] = register(ARMOR_IDS[stage][piece], Item::new, new Item.Properties()
                                .humanoidArmor(ArmorMaterials.IRON, types[piece])
                                .component(DataComponents.EQUIPPABLE, look).fireResistant(),
                        ARMOR_NAMES[stage][piece], colors[stage],
                        line("Farming Fortune: +" + (stage + 1) * 25, ChatFormatting.GOLD),
                        line(stage == 1 ? "Divine crop chance: +2.5%" : "Farming armor", ChatFormatting.GRAY),
                        line(rarity[stage] + " ARMOR", colors[stage]));
            }
        }
        HEAVEN_SENT = register("heaven_sent_harvester", Item::new,
                new Item.Properties().hoe(ToolMaterial.NETHERITE, 0.0f, -2.0f).fireResistant()
                        .component(DataComponents.UNBREAKABLE, Unit.INSTANCE),
                "Heaven-Sent Harvester Z", ChatFormatting.RED,
                line("Farming Fortune: +425", ChatFormatting.GOLD), line("Crop Fortune: +400", ChatFormatting.GOLD),
                line("Harvests every crop.", ChatFormatting.GRAY),
                line("+25% divine crop chance", ChatFormatting.AQUA),
                line("Plentiful Harvest: 2x2 area", ChatFormatting.GREEN),
                line("FABLED HARVESTER", ChatFormatting.RED));
        VEGETABLE_BRACELET = register("vegetable_bracelet", Item::new, new Item.Properties().stacksTo(1),
                "Vegetable Bracelet", ChatFormatting.BLUE,
                line("+10 Farming Fortune, +1 per tool tier held", ChatFormatting.GOLD),
                line("RARE TALISMAN", ChatFormatting.BLUE));
        HEAVENS_HUNTER = register("heavens_hunter", Item::new, new Item.Properties().stacksTo(1),
                "Heaven's Hunter", ChatFormatting.GOLD,
                line("+2% divine crop chance", ChatFormatting.AQUA),
                line("LEGENDARY TALISMAN", ChatFormatting.GOLD));
        GODGRAIN = register("godgrain", Item::new, new Item.Properties().fireResistant()
                .component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true), "Godgrain", ChatFormatting.AQUA);
        ENCHANTED_CACTUS = register("enchanted_cactus", Item::new, new Item.Properties()
                .component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true), "Enchanted Cactus", ChatFormatting.BLUE);
        COMPACTOR = register("compacter", Compactor::new, new Item.Properties().stacksTo(1), "Compacter",
                ChatFormatting.BLUE, line("Keep an item inside to compact", ChatFormatting.GRAY),
                line("that material from your inventory.", ChatFormatting.GRAY));
        for (Crop crop : Crop.values()) {
            register("bucket_of_enchanted_" + crop.id, Item::new, new Item.Properties().stacksTo(64),
                    "Bucket of Enchanted " + crop.title.replace("Cacti", "Cactus").replace("Cane", "Sugar Cane"),
                    ChatFormatting.DARK_PURPLE);
        }
        for (String id : new String[] {"sugar_cane", "cactus", "nether_wart"}) {
            String name = id.equals("sugar_cane") ? "Sugar Cane" : id.equals("cactus") ? "Cactus" : "Nether Wart";
            register("divine_" + id, Item::new, new Item.Properties().fireResistant()
                    .component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true), "Divine " + name,
                    ChatFormatting.AQUA);
        }
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
                .register(tab -> ALL.forEach(tab::accept));

        Harvest.initialize();
        Compactor.initialize();
        loot();
        trader();
    }

    private static void loot() {
        LootTableEvents.MODIFY.register((key, table, source, registries) -> {
            if (!key.identifier().getPath().startsWith("chests/village/")) return;
            for (Item piece : ARMOR[0]) {
                table.withPool(LootPool.lootPool().setRolls(ConstantValue.exactly(1))
                        .when(LootItemRandomChanceCondition.randomChance(0.10f))
                        .add(LootItem.lootTableItem(piece)));
            }
        });
    }

    /** New wandering traders have a 0.5% chance to sell Harvesting IV. */
    private static void trader() {
        rolled = AttachmentRegistry.create(Identifier.fromNamespaceAndPath(MOD_ID, "trade_rolled"),
                builder -> builder.persistent(com.mojang.serialization.Codec.BOOL));
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity.getType() == EntityTypes.WANDERING_TRADER) NEW_TRADERS.add(entity);
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (Entity entity : NEW_TRADERS) {
                if (entity.getAttachedOrElse(rolled, false) || !(entity instanceof Merchant merchant)) continue;
                entity.setAttached(rolled, true);
                if (entity.level().getRandom().nextInt(200) != 0) continue;
                ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
                book.enchant(entity.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                        .getOrThrow(HARVESTING), 4);
                merchant.getOffers().add(new MerchantOffer(new ItemCost(Items.EMERALD, 64), book, 1, 10, 0.05f));
            }
            NEW_TRADERS.clear();
        });
    }
}

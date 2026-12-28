package com.example.farming;

/** The nine crops that have their own tools. */
public enum Crop {
    WHEAT("wheat", "Wheat", "Hoe", "minecraft:wheat", "wheat", "hyperion:enchanted_wheat", "hyperion:divine_wheat"),
    CARROT("carrot", "Carrot", "Hoe", "minecraft:carrot", "carrots", "hyperion:enchanted_carrot", "hyperion:divine_carrot"),
    POTATO("potato", "Potato", "Hoe", "minecraft:potato", "potatoes", "hyperion:enchanted_potato", "hyperion:divine_potato"),
    CANE("cane", "Cane", "Sickle", "minecraft:sugar_cane", "sugar_cane", "hyperion:enchanted_sugar_cane", "skynilla_farming:divine_sugar_cane"),
    CACTUS("cactus", "Cacti", "Sickle", "minecraft:cactus", "cactus", "skynilla_farming:enchanted_cactus", "skynilla_farming:divine_cactus"),
    MELON("melon", "Melon", "Axe", "minecraft:melon_slice", "melon", "hyperion:enchanted_melon_slice", "hyperion:divine_melon"),
    PUMPKIN("pumpkin", "Pumpkin", "Axe", "minecraft:pumpkin", "pumpkin", "hyperion:enchanted_pumpkin", "hyperion:divine_pumpkin"),
    COCOA("cocoa", "Cocoa", "Sickle", "minecraft:cocoa_beans", "cocoa", "hyperion:enchanted_cocoa_beans", "hyperion:divine_cocoa_bean"),
    WART("wart", "Wart", "Hoe", "minecraft:nether_wart", "nether_wart", "hyperion:enchanted_nether_wart", "skynilla_farming:divine_nether_wart");

    public final String id;
    public final String title;
    public final String tool;
    public final String produce;
    public final String block;
    public final String enchanted;
    public final String divine;

    Crop(String id, String title, String tool, String produce, String block, String enchanted, String divine) {
        this.id = id;
        this.title = title;
        this.tool = tool;
        this.produce = produce;
        this.block = block;
        this.enchanted = enchanted;
        this.divine = divine;
    }

    public static Crop ofBlock(String blockName) {
        for (Crop crop : values()) {
            if (crop.block.equals(blockName)) return crop;
        }
        return null;
    }

    /** Stage 0 is the villager tool, 1 the harvester tool, 2 the divine tool. */
    public String toolName(int stage) {
        String owner = stage == 2 ? "Divine" : this == WART ? (stage == 0 ? "Piglin's" : "Witch's")
                : stage == 0 ? "Villager's" : "Harvester's";
        return owner + " " + title + " " + tool;
    }
}

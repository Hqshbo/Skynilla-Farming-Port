package com.example.farming;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;

/** Items kept inside are samples: matching materials you carry are compacted every second. */
public class Compactor extends Item {
    private static final int SIZE = 27;

    public Compactor(Item.Properties properties) {
        super(properties);
    }

    private static NonNullList<ItemStack> contents(ItemStack stack) {
        NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(items);
        return items;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack compactor = player.getItemInHand(hand);
        if (!level.isClientSide()) {
            player.openMenu(new SimpleMenuProvider((id, inventory, user) -> new Menu(id, inventory, compactor),
                    Component.literal("Compacter")));
        }
        return InteractionResult.SUCCESS;
    }

    private static class Menu extends ChestMenu {
        private final SimpleContainer box;
        private final ItemStack compactor;

        Menu(int id, Inventory inventory, ItemStack compactor) {
            this(id, inventory, compactor, new SimpleContainer(SIZE));
        }

        private Menu(int id, Inventory inventory, ItemStack compactor, SimpleContainer box) {
            super(MenuType.GENERIC_9x3, id, inventory, box, 3);
            this.box = box;
            this.compactor = compactor;
            NonNullList<ItemStack> saved = contents(compactor);
            for (int slot = 0; slot < SIZE; slot++) box.setItem(slot, saved.get(slot));
        }

        private void save() {
            List<ItemStack> items = new ArrayList<>();
            for (int slot = 0; slot < SIZE; slot++) items.add(box.getItem(slot).copy());
            compactor.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
        }

        @Override
        public void clicked(int slot, int button, ContainerInput input, Player player) {
            // The open Compacter itself must not move, or its contents could be copied
            boolean self = slot >= 0 && slot < slots.size() && getSlot(slot).getItem() == compactor
                    || input.name().equals("SWAP") && player.getInventory().getItem(button) == compactor;
            if (!self) {
                super.clicked(slot, button, input, player);
                save();
            }
            sendAllDataToRemote();
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            if (getSlot(index).getItem() == compactor) return ItemStack.EMPTY;
            ItemStack moved = super.quickMoveStack(player, index);
            save();
            return moved;
        }
    }

    /** What a sample turns its materials into: how many are needed, and the result. */
    private record Step(Item input, int needed, Item output) {}

    private static Item find(String namespace, String path) {
        return Harvest.item(namespace + ":" + path);
    }

    private static Step stepFor(ItemStack sample) {
        var id = BuiltInRegistries.ITEM.getKey(sample.getItem());
        String path = id.getPath();
        if (id.getNamespace().equals("minecraft")) {
            Item air = Harvest.item("minecraft:air");
            if (path.equals("cactus")) return new Step(sample.getItem(), 75, FarmingMod.ENCHANTED_CACTUS);
            Item output = find("hyperion", "enchanted_" + path);
            if (output == air) return null;
            int needed = List.of("coal", "iron_ingot", "copper_ingot", "gold_ingot", "redstone", "lapis_lazuli",
                    "diamond", "emerald", "quartz", "netherite_scrap").contains(path) ? 25
                    : FarmingMod.isEnchantedCrop(new ItemStack(output)) ? 75 : 50;
            return new Step(sample.getItem(), needed, output);
        }
        if (FarmingMod.isEnchantedCrop(sample)) {
            for (Crop crop : Crop.values()) {
                if (crop.enchanted.equals(id.toString())) {
                    return new Step(sample.getItem(), 9, find("skynilla_farming", "bucket_of_enchanted_" + crop.id));
                }
            }
        }
        if (id.getNamespace().equals("hyperion") && path.startsWith("enchanted_")) {
            String base = path.substring("enchanted_".length()).replace("_ingot", "").replace("_lazuli", "")
                    .replace("_scrap", "");
            Item block = find("hyperion", "enchanted_" + base + "_block");
            if (block != Harvest.item("minecraft:air")) return new Step(sample.getItem(), 9, block);
        }
        return null;
    }

    private static void run(ServerPlayer player, ItemStack compactor) {
        Inventory inventory = player.getInventory();
        for (ItemStack sample : contents(compactor)) {
            if (sample.isEmpty()) continue;
            Step step = stepFor(sample);
            if (step == null) continue;
            int have = 0;
            for (int slot = 0; slot < 36; slot++) {
                if (inventory.getItem(slot).is(step.input())) have += inventory.getItem(slot).getCount();
            }
            if (have < step.needed()) continue;
            int left = step.needed();
            for (int slot = 0; slot < 36 && left > 0; slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (!stack.is(step.input())) continue;
                int take = Math.min(left, stack.getCount());
                stack.shrink(take);
                left -= take;
            }
            ItemStack made = new ItemStack(step.output());
            if (!inventory.add(made)) player.drop(made, false);
        }
    }

    public static void initialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 10 != 0) return;
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (player.containerMenu instanceof Menu) continue;
                for (int slot = 0; slot < 36; slot++) {
                    ItemStack stack = player.getInventory().getItem(slot);
                    if (stack.is(FarmingMod.COMPACTOR)) run(player, stack);
                }
            }
        });
    }
}

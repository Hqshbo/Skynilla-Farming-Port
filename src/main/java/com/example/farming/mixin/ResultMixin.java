package com.example.farming.mixin;

import com.example.farming.Recipes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ResultSlot.class)
public abstract class ResultMixin {
    @Shadow @Final private CraftingContainer craftSlots;

    @Inject(method = "onTake", at = @At("HEAD"), cancellable = true)
    private void skynillafarming$consume(Player player, ItemStack carried, CallbackInfo ci) {
        Recipes.Match match = Recipes.match(craftSlots, player);
        if (match == null) return;
        if (match.extraSlot() >= 0) player.getInventory().getItem(match.extraSlot()).shrink(1);
        for (int slot = 0; slot < 9; slot++) {
            if (match.counts()[slot] > 0) craftSlots.removeItem(slot, match.counts()[slot]);
        }
        ci.cancel();
    }
}

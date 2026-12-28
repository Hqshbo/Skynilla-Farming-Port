package com.example.farming.mixin;

import com.example.farming.Recipes;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.CraftingMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CraftingMenu.class)
public abstract class CraftingMixin {
    @Inject(method = "slotsChanged", at = @At("TAIL"))
    private void skynillafarming$result(Container container, CallbackInfo ci) {
        if (!(container instanceof CraftingContainer grid)) return;
        CraftingMenu menu = (CraftingMenu) (Object) this;
        if (!(menu.getSlot(10).container instanceof Inventory inventory)) return;
        if (!(inventory.player instanceof ServerPlayer player)) return;
        Recipes.Match match = Recipes.match(grid, player);
        if (match == null) return;
        menu.getSlot(0).set(match.result());
        menu.setRemoteSlot(0, match.result());
        player.connection.send(new ClientboundContainerSetSlotPacket(
                menu.containerId, menu.incrementStateId(), 0, match.result()));
    }
}

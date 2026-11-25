package com.gugucraft.guguaddons.client.screen;

import com.gugucraft.guguaddons.GuGuAddons;
import com.gugucraft.guguaddons.dungeon.loot.ExpeditionRarity;
import com.gugucraft.guguaddons.menu.ExpeditionCrateMenu;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Chest-style screen with search overlays: magnifier on the slot being searched, dimmed pending slots. */
public class ExpeditionCrateScreen extends AbstractContainerScreen<ExpeditionCrateMenu> {
    private static final ResourceLocation BACKGROUND = ResourceLocation.withDefaultNamespace(
            "textures/gui/container/generic_54.png");
    private static final ResourceLocation MAGNIFIER = ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID,
            "textures/gui/search_magnifier.png");
    private static final int ROWS = 3;

    public ExpeditionCrateScreen(ExpeditionCrateMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageHeight = 114 + ROWS * 18;
        inventoryLabelY = imageHeight - 94;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = (width - imageWidth) / 2;
        int y = (height - imageHeight) / 2;
        graphics.blit(BACKGROUND, x, y, 0, 0, imageWidth, ROWS * 18 + 17);
        graphics.blit(BACKGROUND, x, y + ROWS * 18 + 17, 0, 126, imageWidth, 96);

        int searching = menu.searchingSlot();
        float time = (minecraft != null && minecraft.level != null ? minecraft.level.getGameTime() : 0) + partialTick;
        for (int i = 0; i < 27; i++) {
            Slot slot = menu.slots.get(i);
            int sx = x + slot.x;
            int sy = y + slot.y;
            if (menu.isPending(i)) {
                graphics.fill(sx, sy, sx + 16, sy + 16, 0xC0181818);
                if (i == searching) {
                    int bob = Mth.floor(Mth.sin(time * 0.35F) * 1.5F);
                    int sway = Mth.floor(Mth.cos(time * 0.35F) * 1.5F);
                    graphics.blit(MAGNIFIER, sx + sway, sy + bob, 0, 0, 16, 16, 16, 16);
                    int bar = Mth.floor(menu.searchProgress() * 16.0F);
                    graphics.fill(sx, sy + 15, sx + 16, sy + 16, 0xFF303030);
                    graphics.fill(sx, sy + 15, sx + bar, sy + 16, 0xFF55FF55);
                }
                continue;
            }
            ItemStack stack = slot.getItem();
            if (!stack.isEmpty()) {
                int color = ExpeditionRarity.of(stack).slotColor();
                if (color != 0) {
                    graphics.fill(sx, sy, sx + 16, sy + 16, color);
                }
            }
        }
    }
}

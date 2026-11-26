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

/**
 * Search screen: unrevealed slots are shuttered, the slot being searched gets a frame, the animated magnifier and a
 * progress line, revealed items sit on a rarity frame.
 */
public class ExpeditionCrateScreen extends AbstractContainerScreen<ExpeditionCrateMenu> {
    private static final ResourceLocation BACKGROUND = texture("expedition_container");
    /**
     * A plain 16x128 strip of 8 frames, stepped here. It must not get an animation .mcmeta: GeckoLib turns such
     * textures into a single animated 16x16 frame, and the frame lookup below would then stretch one 2 px slice.
     */
    private static final ResourceLocation MAGNIFIER = texture("search_magnifier_anim");
    private static final int MAGNIFIER_FRAMES = 8;
    private static final int MAGNIFIER_FRAME_TICKS = 2;
    /** Sprites on the right of the background texture. */
    private static final int SHUTTER_U = 180;
    private static final int FRAME_U = 200;
    private static final int TITLE_COLOR = 0xFFFFF0C8;
    private static final ResourceLocation[] RARITY_FRAMES = new ResourceLocation[ExpeditionRarity.values().length];

    static {
        for (ExpeditionRarity rarity : ExpeditionRarity.values()) {
            RARITY_FRAMES[rarity.ordinal()] = texture("rarity_" + rarity.getSerializedName());
        }
    }

    public ExpeditionCrateScreen(ExpeditionCrateMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageHeight = 166;
        inventoryLabelY = imageHeight - 94;
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID, "textures/gui/" + name + ".png");
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, TITLE_COLOR, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0x404040, false);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        graphics.blit(BACKGROUND, x, y, 0, 0, imageWidth, imageHeight);

        int searching = menu.searchingSlot();
        float time = (minecraft != null && minecraft.level != null ? minecraft.level.getGameTime() : 0) + partialTick;
        int frame = Mth.floor(time / MAGNIFIER_FRAME_TICKS) % MAGNIFIER_FRAMES;
        for (int i = 0; i < 27; i++) {
            Slot slot = menu.slots.get(i);
            int sx = x + slot.x;
            int sy = y + slot.y;
            if (menu.isPending(i)) {
                graphics.blit(BACKGROUND, sx, sy, SHUTTER_U, 0, 16, 16);
                if (i == searching) {
                    graphics.blit(BACKGROUND, sx - 1, sy - 1, FRAME_U, 0, 18, 18);
                    graphics.blit(MAGNIFIER, sx, sy, 0, frame * 16, 16, 16, 16, 16 * MAGNIFIER_FRAMES);
                    int bar = Mth.floor(menu.searchProgress() * 16.0F);
                    graphics.fill(sx, sy + 15, sx + 16, sy + 16, 0xFF141722);
                    graphics.fill(sx, sy + 15, sx + bar, sy + 16, 0xFF64F0F7);
                }
                continue;
            }
            ItemStack stack = slot.getItem();
            if (!stack.isEmpty()) {
                graphics.blit(RARITY_FRAMES[ExpeditionRarity.of(stack).ordinal()], sx, sy, 0, 0, 16, 16, 16, 16);
            }
        }
    }
}

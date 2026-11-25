package com.gugucraft.guguaddons.client.screen;

import java.util.ArrayList;
import java.util.List;

import com.gugucraft.guguaddons.dungeon.permit.ExpeditionModifier;
import com.gugucraft.guguaddons.dungeon.permit.ExpeditionModifiers;
import com.gugucraft.guguaddons.dungeon.permit.PermitNetwork;
import com.gugucraft.guguaddons.item.ExpeditionModifierNames;
import com.gugucraft.guguaddons.menu.PermitWorkbenchMenu;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** Permit workbench: capacity, the modifier list with add/remove buttons, permit and material slots. */
public class PermitWorkbenchScreen extends AbstractContainerScreen<PermitWorkbenchMenu> {
    private static final int LIST_X = 40;
    private static final int LIST_Y = 18;
    private static final int LIST_W = 162;
    private static final int ROW_H = 13;
    private static final int ROWS = 8;

    private int scroll;

    public PermitWorkbenchScreen(PermitWorkbenchMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 210;
        imageHeight = 222;
        inventoryLabelX = 35;
        inventoryLabelY = 129;
    }

    private List<ExpeditionModifier.Summary> rows() {
        return new ArrayList<>(ExpeditionModifiers.summaries());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        ExpeditionModifier.Summary hovered = rowAt(mouseX, mouseY);
        if (hovered != null && hoveredSlot == null) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable(ExpeditionModifierNames.nameKey(hovered.id()))
                    .withStyle(hovered.cost() > 0 ? ChatFormatting.GREEN : ChatFormatting.RED));
            lines.add(Component.translatable(ExpeditionModifierNames.descKey(hovered.id()))
                    .withStyle(ChatFormatting.GRAY));
            if (hovered.cost() > 0 && hovered.hasMaterial()) {
                Item material = BuiltInRegistries.ITEM.get(hovered.material());
                lines.add(Component.translatable("screen.guguaddons.permit_workbench.material", hovered.count(),
                        material.getDescription()).withStyle(ChatFormatting.YELLOW));
            }
            if (hovered.minTier() > 1) {
                lines.add(Component.translatable("screen.guguaddons.permit_workbench.min_tier", hovered.minTier())
                        .withStyle(ChatFormatting.YELLOW));
            }
            graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        graphics.fill(x, y, x + imageWidth, y + imageHeight, 0xFF8B7B63);
        graphics.fill(x + 2, y + 2, x + imageWidth - 2, y + imageHeight - 2, 0xFFC6B694);
        graphics.fill(x + LIST_X - 1, y + LIST_Y - 1, x + LIST_X + LIST_W + 1, y + LIST_Y + ROWS * ROW_H + 1,
                0xFF3A3328);
        for (Slot slot : menu.slots) {
            graphics.fill(x + slot.x - 1, y + slot.y - 1, x + slot.x + 17, y + slot.y + 17, 0xFF5C5347);
            graphics.fill(x + slot.x, y + slot.y, x + slot.x + 16, y + slot.y + 16, 0xFF8F8574);
        }

        List<ExpeditionModifier.Summary> rows = rows();
        List<ResourceLocation> applied = menu.applied();
        int tier = menu.tier();
        int free = tier > 0 ? ExpeditionModifiers.freeCapacityFromSummaries(ExpeditionModifiers.baseCapacity(tier),
                applied) : 0;
        scroll = Mth.clamp(scroll, 0, Math.max(0, rows.size() - ROWS));
        for (int i = 0; i < ROWS && i + scroll < rows.size(); i++) {
            ExpeditionModifier.Summary row = rows.get(i + scroll);
            int ry = y + LIST_Y + i * ROW_H;
            boolean on = applied.contains(row.id());
            if (on) {
                graphics.fill(x + LIST_X, ry, x + LIST_X + LIST_W, ry + ROW_H - 1, 0xFF4E6B3A);
            }
            if (row.cost() > 0 && row.hasMaterial()) {
                ItemStack icon = new ItemStack(BuiltInRegistries.ITEM.get(row.material()));
                graphics.pose().pushPose();
                graphics.pose().translate(x + LIST_X + 1, ry + 1, 0);
                graphics.pose().scale(0.68F, 0.68F, 1.0F);
                graphics.renderItem(icon, 0, 0);
                graphics.pose().popPose();
            }
            Component name = Component.translatable(ExpeditionModifierNames.nameKey(row.id()));
            int color = row.cost() > 0 ? 0xFFB5F5A0 : 0xFFF5A0A0;
            graphics.drawString(font, font.plainSubstrByWidth(name.getString(), LIST_W - 50), x + LIST_X + 14, ry + 2,
                    color, false);
            String cost = row.cost() > 0 ? "-" + row.cost() : "+" + (-row.cost());
            graphics.drawString(font, cost, x + LIST_X + LIST_W - 32, ry + 2, 0xFFE0D8C0, false);
            boolean enabled = on || canAdd(row, tier, free);
            int bx = x + LIST_X + LIST_W - 12;
            graphics.fill(bx, ry + 1, bx + 10, ry + 11, enabled ? 0xFF6E6350 : 0xFF403A30);
            graphics.drawCenteredString(font, on ? "-" : "+", bx + 5, ry + 2, enabled ? 0xFFFFFFFF : 0xFF777777);
        }
        Component capacity = tier > 0
                ? Component.translatable("screen.guguaddons.permit_workbench.capacity", free,
                        ExpeditionModifiers.baseCapacity(tier))
                : Component.translatable("screen.guguaddons.permit_workbench.insert");
        graphics.drawString(font, capacity, x + LIST_X, y + LIST_Y + ROWS * ROW_H + 4, free < 0 ? 0xFFAA2222
                : 0xFF3A3328, false);
    }

    private boolean canAdd(ExpeditionModifier.Summary row, int tier, int free) {
        if (tier <= 0 || tier < row.minTier() || free - row.cost() < 0) {
            return false;
        }
        if (row.cost() > 0 && row.hasMaterial()) {
            ItemStack material = menu.material();
            return material.is(BuiltInRegistries.ITEM.get(row.material())) && material.getCount() >= row.count();
        }
        return true;
    }

    private ExpeditionModifier.Summary rowAt(double mouseX, double mouseY) {
        int rx = (int) mouseX - leftPos - LIST_X;
        int ry = (int) mouseY - topPos - LIST_Y;
        if (rx < 0 || rx >= LIST_W || ry < 0 || ry >= ROWS * ROW_H) {
            return null;
        }
        int index = ry / ROW_H + scroll;
        List<ExpeditionModifier.Summary> rows = rows();
        return index < rows.size() ? rows.get(index) : null;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        ExpeditionModifier.Summary row = rowAt(mouseX, mouseY);
        int rx = (int) mouseX - leftPos - LIST_X;
        if (row != null && rx >= LIST_W - 12 && menu.tier() > 0) {
            boolean on = menu.applied().contains(row.id());
            PacketDistributor.sendToServer(new PermitNetwork.WorkbenchActionC2SPayload(menu.containerId, !on,
                    row.id()));
            if (minecraft != null) {
                minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                        net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (rowAt(mouseX, mouseY) != null || (mouseX >= leftPos + LIST_X && mouseX < leftPos + LIST_X + LIST_W)) {
            scroll -= (int) Math.signum(scrollY);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
}

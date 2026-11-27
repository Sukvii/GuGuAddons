package com.gugucraft.guguaddons.client.screen;

import java.util.ArrayList;
import java.util.List;

import com.gugucraft.guguaddons.GuGuAddons;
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
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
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
    private static final ResourceLocation BACKGROUND = ResourceLocation.fromNamespaceAndPath(GuGuAddons.MODID,
            "textures/gui/permit_workbench.png");
    /** Sprites to the right of / below the panel in the background texture. */
    private static final int BUTTON_U = 212;
    private static final int BUTTON_HOVER_U = 224;
    private static final int BUTTON_DISABLED_U = 236;
    private static final int PIP_U = 212;
    private static final int PIP_V = 14;
    private static final int PIP_FREE = 0;
    private static final int PIP_USED = 1;
    private static final int PIP_OVER = 2;
    private static final int PIP_EMPTY = 3;
    private static final int PIP_W = 8;
    /** Fewest lamps drawn, lit or not. */
    private static final int MIN_PIPS = 8;
    private static final int PIP_STEP = 10;
    /** Narrowest lamp pitch (a 2 px lamp and a 1 px gap). */
    private static final int MIN_PIP_STEP = 3;
    private static final int PIP_X = 120;
    private static final int PIP_Y = 128;
    /** Inner width of the lamp bar frame in the background texture. */
    private static final int PIP_BAR_W = 82;
    private static final int ROW_ON_V = 226;
    private static final int ROW_DRAWBACK_V = 240;
    private static final int TITLE_COLOR = 0xFFFFF0C8;

    private int scroll;

    public PermitWorkbenchScreen(PermitWorkbenchMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 210;
        imageHeight = 222;
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        // No inventory label: the capacity row sits right above the player inventory.
        graphics.drawString(font, title, titleLabelX, titleLabelY, TITLE_COLOR, false);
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
        graphics.blit(BACKGROUND, x, y, 0, 0, imageWidth, imageHeight);

        int tier = menu.tier();
        if (tier <= 0) {
            // No permit: only the hint, the modifier list appears once a permit is in.
            Component hint = Component.translatable("screen.guguaddons.permit_workbench.insert");
            List<FormattedCharSequence> lines = font.split(hint, LIST_W - 8);
            int hintY = y + LIST_Y + (ROWS * ROW_H - lines.size() * 10) / 2;
            for (FormattedCharSequence line : lines) {
                graphics.drawString(font, line, x + LIST_X + (LIST_W - font.width(line)) / 2, hintY, 0xFF9AA3B8,
                        false);
                hintY += 10;
            }
            return;
        }

        List<ExpeditionModifier.Summary> rows = rows();
        List<ResourceLocation> applied = menu.applied();
        int base = ExpeditionModifiers.baseCapacity(tier);
        int free = ExpeditionModifiers.freeCapacityFromSummaries(base, applied);
        scroll = Mth.clamp(scroll, 0, Math.max(0, rows.size() - ROWS));
        for (int i = 0; i < ROWS && i + scroll < rows.size(); i++) {
            ExpeditionModifier.Summary row = rows.get(i + scroll);
            int ry = y + LIST_Y + i * ROW_H;
            boolean on = applied.contains(row.id());
            if (on) {
                graphics.blit(BACKGROUND, x + LIST_X, ry, 0, row.cost() > 0 ? ROW_ON_V : ROW_DRAWBACK_V, LIST_W,
                        ROW_H - 1);
            }
            if (row.cost() > 0 && row.hasMaterial()) {
                ItemStack icon = new ItemStack(BuiltInRegistries.ITEM.get(row.material()));
                graphics.pose().pushPose();
                graphics.pose().translate(x + LIST_X + 2, ry + 1, 0);
                graphics.pose().scale(0.625F, 0.625F, 1.0F);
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
            boolean hover = enabled && mouseX >= bx && mouseX < bx + 10 && mouseY >= ry + 1 && mouseY < ry + 11;
            int u = !enabled ? BUTTON_DISABLED_U : hover ? BUTTON_HOVER_U : BUTTON_U;
            graphics.blit(BACKGROUND, bx, ry + 1, u, 0, 10, 10);
            graphics.drawCenteredString(font, on ? "-" : "+", bx + 5, ry + 2, enabled ? 0xFFFFFFFF : 0xFF777777);
        }

        // Free / total, where drawbacks raise the total above the permit's base capacity.
        int total = base + bonusCapacity(rows, applied);
        int used = total - free;
        Component capacity = Component.translatable("screen.guguaddons.permit_workbench.capacity", free, total);
        int textX = Math.min(LIST_X, PIP_X - 4 - font.width(capacity));
        graphics.drawString(font, capacity, x + textX, y + PIP_Y, free < 0 ? 0xFFAA2222 : 0xFF3A3328, false);
        // One lamp for every capacity point this permit could reach (its base plus every drawback it may take),
        // drawn unlit up front and lit as capacity is gained, so the bar keeps its layout while modifiers change.
        // Lit lamps: used first (red past the total), then free.
        int lamps = Math.max(MIN_PIPS, Math.max(maxCapacity(rows, tier, base), Math.max(total, used)));
        lamps = Math.min(lamps, (PIP_BAR_W + 1) / MIN_PIP_STEP);
        int step = Math.min(PIP_STEP, (PIP_BAR_W + 1) / lamps);
        int width = Math.min(PIP_W, step - 1);
        int left = x + PIP_X + (PIP_BAR_W - (lamps * step - (step - width))) / 2;
        for (int i = 0; i < lamps; i++) {
            int kind = i < used ? (i < total ? PIP_USED : PIP_OVER) : i < total ? PIP_FREE : PIP_EMPTY;
            drawLamp(graphics, left + i * step, y + PIP_Y, kind, width);
        }
    }

    /**
     * A lamp narrowed from its 8 px sprite: both border columns kept, the flat inside cut to fit, so thin lamps look
     * like the full-size ones.
     */
    private static void drawLamp(GuiGraphics graphics, int x, int y, int kind, int width) {
        int u = PIP_U + kind * 10;
        graphics.blit(BACKGROUND, x, y, u, PIP_V, 1, 7);
        if (width > 2) {
            graphics.blit(BACKGROUND, x + 1, y, u + 1, PIP_V, width - 2, 7);
        }
        graphics.blit(BACKGROUND, x + width - 1, y, u + PIP_W - 1, PIP_V, 1, 7);
    }

    /** The permit's base capacity plus everything the drawbacks open to its tier could add. */
    private static int maxCapacity(List<ExpeditionModifier.Summary> rows, int tier, int base) {
        int max = base;
        for (ExpeditionModifier.Summary row : rows) {
            if (row.cost() < 0 && row.minTier() <= tier) {
                max -= row.cost();
            }
        }
        return max;
    }

    /** Capacity granted by applied drawbacks (negative cost). */
    private static int bonusCapacity(List<ExpeditionModifier.Summary> rows, List<ResourceLocation> applied) {
        int bonus = 0;
        for (ExpeditionModifier.Summary row : rows) {
            if (row.cost() < 0 && applied.contains(row.id())) {
                bonus -= row.cost();
            }
        }
        return bonus;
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
        if (menu.tier() <= 0) {
            return null;
        }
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
        if (menu.tier() > 0 && mouseX >= leftPos + LIST_X && mouseX < leftPos + LIST_X + LIST_W) {
            scroll -= (int) Math.signum(scrollY);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
}

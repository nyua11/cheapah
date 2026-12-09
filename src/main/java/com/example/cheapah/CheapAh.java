package com.example.cheapah;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class CheapAh implements ClientModInitializer {

    // Ключевые слова в названии окна (в нижнем регистре). Поправьте под Poketime.
    private static final String[] TITLES = {"аукцион", "auction", "поиск", "search"};

    // Ищет в описании предмета строку вида "Цена: 1 234". Поправьте под Poketime.
    private static final Pattern PRICE =
            Pattern.compile("(?iu)(цена|price|стоимость)[^\\d]*(\\d[\\d\\s,.']*)");

    // Запасной вариант: первое число перед знаком $ (например "132.000$")
    private static final Pattern PRICE_DOLLAR =
            Pattern.compile("(\\d[\\d\\s,.']*)\\s*\\$");

    private static final int BOX_W = 120;
    private static final int BOX_H = 30;

    @Override
    public void onInitializeClient() {
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!(screen instanceof GenericContainerScreen gs) || !isAuction(gs)) return;

            ScreenEvents.afterRender(screen).register((s, ctx, mx, my, delta) -> render(gs, ctx, mx, my));

            // Возвращаем false, чтобы отменить обычный клик, если нажали на нашу кнопку
            ScreenMouseEvents.allowMouseClick(screen).register((s, mx, my, btn) -> !onClick(gs, mx, my, btn));
        });
    }

    private static boolean isAuction(GenericContainerScreen gs) {
        // Название окна на Poketime - картинка, поэтому смотрим на размер (6 рядов)
        return gs.getScreenHandler().getRows() == 6;
    }

    private static int guiLeft(GenericContainerScreen gs) {
        return (gs.width - 176) / 2;
    }

    private static int guiTop(GenericContainerScreen gs) {
        int rows = gs.getScreenHandler().getRows();
        return (gs.height - (114 + rows * 18)) / 2;
    }

    private static int boxX(GenericContainerScreen gs) {
        return Math.max(2, guiLeft(gs) - BOX_W - 4);
    }

    private static long price(ItemStack stack) {
        LoreComponent lore = stack.get(DataComponentTypes.LORE);
        if (lore == null) return -1;
        for (Text line : lore.lines()) {
            Matcher m = PRICE.matcher(line.getString());
            if (m.find()) {
                String digits = m.group(2).replaceAll("\\D", "");
                if (!digits.isEmpty() && digits.length() < 18) return Long.parseLong(digits);
            }
        }
        for (Text line : lore.lines()) {
            Matcher m = PRICE_DOLLAR.matcher(line.getString());
            if (m.find()) {
                String digits = m.group(1).replaceAll("\\D", "");
                if (!digits.isEmpty() && digits.length() < 18) return Long.parseLong(digits);
            }
        }
        return -1;
    }

    private record Cheapest(Slot slot, long price) {}

    private static Cheapest findCheapest(GenericContainerScreenHandler handler) {
        Slot best = null;
        long bestPrice = Long.MAX_VALUE;
        int slotCount = handler.getRows() * 9;
        for (int i = 0; i < slotCount; i++) {
            Slot slot = handler.slots.get(i);
            ItemStack stack = slot.getStack();
            if (stack.isEmpty()) continue;
            long total = price(stack);
            if (total < 0) continue;
            long p = total / Math.max(1, stack.getCount()); // цена за штуку
            if (p < bestPrice) {
                bestPrice = p;
                best = slot;
            }
        }
        return best == null ? null : new Cheapest(best, bestPrice);
    }

    private static void render(GenericContainerScreen gs, DrawContext ctx, int mx, int my) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Cheapest c = findCheapest(gs.getScreenHandler());

        int bx = boxX(gs);
        int by = guiTop(gs);
        boolean hover = mx >= bx && mx <= bx + BOX_W && my >= by && my <= by + BOX_H;

        ctx.fill(bx, by, bx + BOX_W, by + BOX_H, hover ? 0xDD1E5A1E : 0xCC000000);
        ctx.drawBorder(bx, by, BOX_W, BOX_H, 0xFF00FF00);

        if (c == null) {
            ctx.drawTextWithShadow(mc.textRenderer, Text.literal("Нет цен"), bx + 6, by + 11, 0xAAAAAA);
            return;
        }

        ctx.drawTextWithShadow(mc.textRenderer, Text.literal("Дешевле всего:"), bx + 6, by + 5, 0xFFFFFF);
        ctx.drawTextWithShadow(mc.textRenderer,
                Text.literal(String.format("%,d", c.price()) + "$ за шт (ЛКМ)"),
                bx + 6, by + 17, 0x55FF55);

        // Зелёная подсветка самого дешёвого слота
        int sx = guiLeft(gs) + c.slot().x;
        int sy = guiTop(gs) + c.slot().y;
        ctx.fill(sx, sy, sx + 16, sy + 16, 0x9900FF00);
    }

    /** @return true, если клик обработан нами */
    private static boolean onClick(GenericContainerScreen gs, double mx, double my, int button) {
        if (button != 0) return false;
        int bx = boxX(gs);
        int by = guiTop(gs);
        if (mx < bx || mx > bx + BOX_W || my < by || my > by + BOX_H) return false;

        Cheapest c = findCheapest(gs.getScreenHandler());
        MinecraftClient mc = MinecraftClient.getInstance();
        if (c != null && mc.interactionManager != null && mc.player != null) {
            mc.interactionManager.clickSlot(
                    gs.getScreenHandler().syncId, c.slot().id, 0, SlotActionType.PICKUP, mc.player);
        }
        return true;
    }
}

package ru.absurdity.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import ru.absurdity.PhoneData;

import java.util.List;

public class PhoneScreen extends Screen {
    private static final int W = 220;
    private static final int H = 230;
    private static final String[] TABS = {"СМС", "Банк", "Доска", "Заказ", "Люди"};

    private static int tab;
    private PhoneData data;
    private TextFieldWidget input;
    private int left;
    private int top;

    public PhoneScreen(PhoneData data) {
        super(Text.literal("Смартфон"));
        this.data = data;
    }

    public void update(PhoneData fresh) {
        this.data = fresh;
        clearAndInit();
    }

    private void command(String command) {
        if (client != null && client.player != null) client.player.networkHandler.sendChatCommand(command);
    }

    private void button(String label, int x, int y, int width, Runnable action) {
        addDrawableChild(ButtonWidget.builder(Text.literal(label), b -> action.run())
                .dimensions(x, y, width, 18).build());
    }

    private TextFieldWidget field(String hint, int y) {
        TextFieldWidget field = new TextFieldWidget(textRenderer, left + 10, y, W - 20, 18, Text.literal(hint));
        field.setMaxLength(60);
        addDrawableChild(field);
        return field;
    }

    /** Число из поля ввода, 0 если там не число. */
    private int amount() {
        try {
            return Math.max(0, Integer.parseInt(input.getText().trim()));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        String typed = input == null ? "" : input.getText();
        input = null;

        for (int i = 0; i < TABS.length; i++) {
            int index = i;
            button(TABS[i], left + 5 + i * 42, top + 20, 42, () -> {
                tab = index;
                input = null;
                clearAndInit();
            });
        }

        int bottom = top + H - 24;
        if (tab == 1) {
            input = field("Сумма", top + 95);
            input.setText(typed);
            button("Положить", left + 10, top + 118, 98, () -> {
                if (amount() > 0) command("absurd phone deposit " + amount());
            });
            button("Снять", left + 112, top + 118, 98, () -> {
                if (amount() > 0) command("absurd phone withdraw " + amount());
            });
            button("Погасить долг со счёта", left + 10, top + 140, W - 20, () -> command("absurd phone repay"));
            int y = top + 162;
            for (int i = 0; i < Math.min(3, data.players.size()); i++) {
                String name = data.players.get(i);
                button("Перевести сумму: " + name, left + 10, y, W - 20, () -> {
                    if (amount() > 0) command("absurd phone transfer " + name + " " + amount());
                });
                y += 20;
            }
        } else if (tab == 2) {
            input = field("Объявление", bottom - 22);
            input.setText(typed);
            button("Опубликовать", left + 10, bottom, W - 20, () -> {
                String text = input.getText().trim();
                if (!text.isEmpty()) {
                    input.setText("");
                    command("absurd phone post " + text);
                }
            });
        } else if (tab == 3) {
            String[] goods = {"Звёздная пыль — 10", "Лунная соль — 18", "Радужная мука — 9", "Пыль сомнения — 11"};
            for (int i = 0; i < goods.length; i++) {
                int number = i;
                button(goods[i], left + 10, top + 70 + i * 22, W - 20, () -> command("absurd phone order " + number));
            }
        } else if (tab == 4) {
            int y = top + 60;
            for (String name : data.players) {
                button("Позвонить: " + name, left + 10, y, W - 20, () -> command("absurd phone call " + name));
                y += 20;
            }
        }
        if (tab != 2) {
            button("Камера", left + 10, bottom, 98, () -> {
                command("absurd phone photo");
                ScreenFx.takePhoto();
                close();
            });
            button("Кошелёк Толика", left + 112, bottom, 98, () -> {
                command("absurd wallet");
                close();
            });
        }
    }

    private int lines(DrawContext context, List<String> entries, int y, int maxY) {
        // Новые сверху, пока есть место
        for (int i = entries.size() - 1; i >= 0; i--) {
            List<OrderedText> wrapped = textRenderer.wrapLines(Text.literal(entries.get(i)), W - 20);
            if (y + wrapped.size() * 10 > maxY) break;
            for (OrderedText line : wrapped) {
                context.drawTextWithShadow(textRenderer, line, left + 10, y, 0xFFE8E8E8);
                y += 10;
            }
            y += 3;
        }
        return y;
    }

    private void text(DrawContext context, String value, int y, int color) {
        context.drawTextWithShadow(textRenderer, Text.literal(value), left + 10, y, color);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(left - 4, top - 4, left + W + 4, top + H + 4, 0xFF101014);
        context.fill(left, top, left + W, top + H, 0xFF23303F);
        super.render(context, mouseX, mouseY, delta);
        text(context, "AbsurdOS   ▮▮▯", top + 6, 0xFF9FD0FF);
        switch (tab) {
            case 0 -> {
                if (data.messages.isEmpty()) text(context, "Пока никто не пишет. Подозрительно.", top + 48, 0xFFAAAAAA);
                lines(context, data.messages, top + 46, top + H - 30);
            }
            case 1 -> {
                text(context, "Счёт: " + data.account + " монет", top + 48, 0xFF90EE90);
                text(context, "Наличные: " + data.cash, top + 60, 0xFFE8E8E8);
                text(context, "Долг: " + data.debt + "   Розыск: " + data.wanted, top + 72, 0xFFFF9090);
                text(context, "Сумма:", top + 84, 0xFFAAAAAA);
            }
            case 2 -> lines(context, data.board, top + 46, top + H - 50);
            case 3 -> text(context, "Доставка за 30 секунд. На счёте: " + data.account, top + 52, 0xFFE8E8E8);
            case 4 -> {
                if (data.players.isEmpty()) text(context, "Других абонентов нет в сети.", top + 48, 0xFFAAAAAA);
            }
            default -> { }
        }
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        // Свой фон рисуется в render, стандартное размытие не нужно
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}

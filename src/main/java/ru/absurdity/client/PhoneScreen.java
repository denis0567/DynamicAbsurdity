package ru.absurdity.client;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import ru.absurdity.Business;
import ru.absurdity.Housing;
import ru.absurdity.PhoneData;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Экран смартфона: рабочий стол с иконками и приложения. Все кнопки рисуются сами. */
public class PhoneScreen extends Screen {
    private static final int W = 160;
    private static final int H = 230;

    private static final int WHITE = 0xFFFFFFFF;
    private static final int SOFT = 0xFFA9B4C6;
    private static final int GREEN = 0xFF7CE69A;
    private static final int RED = 0xFFFF8A8A;
    private static final int CARD = 0xFF2B3347;
    private static final int ACCENT = 0xFF3D6BE0;

    private enum App {
        HOME("", ""), SMS("sms", "Сообщения"), BANK("bank", "Банк"), BOARD("board", "Доска"),
        SHOP("shop", "Доставка"), CONTACTS("contacts", "Контакты"), CAMERA("camera", "Камера"),
        TOLIK("tolik", "Толик"), BUSINESS("business", "Бизнес"), HOUSE("house", "Жильё"), GALLERY("gallery", "Галерея"), SETTINGS("settings", "Настройки");

        final String icon;
        final String title;

        App(String icon, String title) {
            this.icon = icon;
            this.title = title;
        }
    }

    /** Кликабельная область, пересобирается каждый кадр. */
    private record Hit(int x, int y, int w, int h, Runnable action) {}

    private static String seenMessage = "";

    private final List<Hit> hits = new ArrayList<>();
    private PhoneData data;
    private App app = App.HOME;
    private TextFieldWidget input;
    private int left;
    private int top;
    private int scroll;
    private boolean confirmSell;

    public PhoneScreen(PhoneData data) {
        super(Text.literal("Смартфон"));
        this.data = data;
    }

    public void update(PhoneData fresh) {
        this.data = fresh;
        if (app == App.SMS) markRead();
    }

    private String lastMessage() {
        return data.messages.isEmpty() ? "" : data.messages.get(data.messages.size() - 1);
    }

    private void markRead() {
        seenMessage = lastMessage();
    }

    private void command(String command) {
        if (client != null && client.player != null) client.player.networkHandler.sendChatCommand(command);
    }

    private void open(App next) {
        app = next;
        scroll = 0;
        input = null;
        confirmSell = false;
        if (next == App.SMS) markRead();
        clearAndInit();
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        String typed = input == null ? "" : input.getText();
        input = null;
        if (app == App.BANK) input = field("Сумма", left + 10, top + 114, 60);
        if (app == App.BOARD) input = field("Объявление", left + 8, top + H - 38, W - 38);
        if (input != null) input.setText(typed);
    }

    private TextFieldWidget field(String hint, int x, int y, int width) {
        TextFieldWidget field = new TextFieldWidget(textRenderer, x, y, width, 16, Text.literal(hint));
        field.setMaxLength(60);
        addDrawableChild(field);
        return field;
    }

    private int amount() {
        if (input == null) return 0;
        try {
            return Math.max(0, Integer.parseInt(input.getText().trim()));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    // ---------- рисование ----------

    /** Прямоугольник со срезанными уголками. */
    private static void round(DrawContext context, int x, int y, int w, int h, int color) {
        context.fill(x + 2, y, x + w - 2, y + h, color);
        context.fill(x + 1, y + 1, x + 2, y + h - 1, color);
        context.fill(x + w - 2, y + 1, x + w - 1, y + h - 1, color);
        context.fill(x, y + 2, x + 1, y + h - 2, color);
        context.fill(x + w - 1, y + 2, x + w, y + h - 2, color);
    }

    private void text(DrawContext context, String value, int x, int y, int color) {
        context.drawTextWithShadow(textRenderer, Text.literal(value), x, y, color);
    }

    private void centered(DrawContext context, String value, int x, int y, int color) {
        context.drawCenteredTextWithShadow(textRenderer, Text.literal(value), x, y, color);
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void button(DrawContext context, int mx, int my, String label, int x, int y, int w, int color, Runnable action) {
        boolean hover = inside(mx, my, x, y, w, 16);
        round(context, x, y, w, 16, color);
        if (hover) round(context, x, y, w, 16, 0x30FFFFFF);
        centered(context, textRenderer.trimToWidth(label, w - 4), x + w / 2, y + 4, WHITE);
        hits.add(new Hit(x, y, w, 16, action));
    }

    private void icon(DrawContext context, App target, int x, int y) {
        Identifier id = Identifier.of("dynamic_absurdity", "textures/gui/phone/" + target.icon + ".png");
        context.drawTexture(RenderPipelines.GUI_TEXTURED, id, x, y, 0, 0, 32, 32, 32, 32);
    }

    /** Список карточек, новые сверху, прокручивается колесом. */
    private void cards(DrawContext context, List<String> entries, int from, int to, String empty) {
        if (entries.isEmpty()) {
            centered(context, empty, left + W / 2, from + 30, SOFT);
            return;
        }
        scroll = Math.max(0, Math.min(scroll, entries.size() - 1));
        int y = from;
        for (int i = entries.size() - 1 - scroll; i >= 0; i--) {
            String entry = entries.get(i);
            int colon = entry.indexOf(": ");
            String author = colon > 0 ? entry.substring(0, colon) : "";
            String body = colon > 0 ? entry.substring(colon + 2) : entry;
            List<OrderedText> lines = textRenderer.wrapLines(Text.literal(body), W - 24);
            int h = 17 + lines.size() * 10;
            if (y + h > to) break;
            round(context, left + 6, y, W - 12, h, CARD);
            text(context, author, left + 11, y + 4, 0xFF8FB8FF);
            int lineY = y + 14;
            for (OrderedText line : lines) {
                context.drawTextWithShadow(textRenderer, line, left + 11, lineY, WHITE);
                lineY += 10;
            }
            y += h + 4;
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        hits.clear();
        // корпус и экран
        round(context, left - 6, top - 5, W + 12, H + 10, 0xFF3A3D47);
        round(context, left - 4, top - 3, W + 8, H + 6, 0xFF0B0C10);
        if (app == App.HOME) context.fillGradient(left, top, left + W, top + H, 0xFF3B2A78, 0xFF0F4A63);
        else context.fill(left, top, left + W, top + H, 0xFF171C29);
        super.render(context, mouseX, mouseY, delta);

        statusBar(context);
        if (app == App.HOME) {
            home(context, mouseX, mouseY);
        } else {
            header(context, mouseX, mouseY);
            switch (app) {
                case SMS -> cards(context, data.messages, top + 34, top + H - 20, "Никто не пишет...");
                case BANK -> bank(context, mouseX, mouseY);
                case BOARD -> board(context, mouseX, mouseY);
                case SHOP -> shop(context, mouseX, mouseY);
                case CONTACTS -> contacts(context, mouseX, mouseY);
                case CAMERA -> camera(context, mouseX, mouseY);
                case TOLIK -> tolik(context, mouseX, mouseY);
                case BUSINESS -> business(context, mouseX, mouseY);
                case HOUSE -> house(context, mouseX, mouseY);
                case GALLERY -> gallery(context, mouseX, mouseY);
                case SETTINGS -> settings(context, mouseX, mouseY);
                default -> { }
            }
        }
        // полоска «домой»
        round(context, left + W / 2 - 25, top + H - 7, 50, 4, 0xFFDDDDDD);
        hits.add(new Hit(left + W / 2 - 35, top + H - 13, 70, 13, () -> open(App.HOME)));
    }

    private void statusBar(DrawContext context) {
        if (client != null && client.world != null) {
            long time = client.world.getTimeOfDay() % 24000;
            long hours = (time / 1000 + 6) % 24;
            long minutes = time % 1000 * 60 / 1000;
            text(context, String.format("%02d:%02d", hours, minutes), left + 6, top + 4, WHITE);
        }
        // вырез камеры, сигнал и батарея
        round(context, left + W / 2 - 18, top + 2, 36, 9, 0xFF000000);
        for (int i = 0; i < 4; i++) {
            context.fill(left + W - 38 + i * 3, top + 10 - i * 2, left + W - 36 + i * 3, top + 11, WHITE);
        }
        context.fill(left + W - 22, top + 4, left + W - 8, top + 11, WHITE);
        context.fill(left + W - 21, top + 5, left + W - 9, top + 10, 0xFF202020);
        context.fill(left + W - 20, top + 6, left + W - 13, top + 9, GREEN);
        context.fill(left + W - 8, top + 6, left + W - 6, top + 9, WHITE);
    }

    private void home(DrawContext context, int mx, int my) {
        centered(context, "AbsurdOS", left + W / 2, top + 18, 0xFFE0D8FF);
        App[] apps = App.values();
        for (int i = 1; i < apps.length; i++) {
            App target = apps[i];
            int x = left + 11 + ((i - 1) % 3) * 53;
            int y = top + 31 + ((i - 1) / 3) * 47;
            icon(context, target, x, y);
            if (inside(mx, my, x, y, 32, 32)) round(context, x, y, 32, 32, 0x35FFFFFF);
            centered(context, target.title, x + 16, y + 34, WHITE);
            if (target == App.SMS && !lastMessage().equals(seenMessage)) {
                round(context, x + 25, y - 4, 11, 11, 0xFFE8404A);
                centered(context, "!", x + 31, y - 2, WHITE);
            }
            hits.add(new Hit(x - 5, y, 42, 43, () -> {
                if (target == App.CAMERA || target == App.GALLERY || target == App.SETTINGS) open(target);
                else {
                    command("absurd phone refresh");
                    open(target);
                }
            }));
        }
    }

    private void header(DrawContext context, int mx, int my) {
        context.fill(left, top + 15, left + W, top + 30, 0xFF222A3D);
        text(context, "<", left + 8, top + 19, inside(mx, my, left, top + 15, 24, 15) ? WHITE : SOFT);
        centered(context, app.title, left + W / 2, top + 19, WHITE);
        hits.add(new Hit(left, top + 15, 24, 15, () -> open(App.HOME)));
    }

    private void bank(DrawContext context, int mx, int my) {
        round(context, left + 8, top + 36, W - 16, 54, ACCENT);
        text(context, "Счёт", left + 14, top + 41, 0xFFD5E0FF);
        text(context, data.account + " монет", left + 14, top + 53, WHITE);
        text(context, "Наличные: " + data.cash, left + 14, top + 66, 0xFFD5E0FF);
        text(context, "Долг: " + data.debt, left + 14, top + 77, data.debt > 0 ? 0xFFFFD0D0 : 0xFFD5E0FF);

        text(context, "Сумма перевода:", left + 10, top + 101, SOFT);
        int[] quick = {10, 50};
        for (int i = 0; i < quick.length; i++) {
            int value = quick[i];
            button(context, mx, my, Integer.toString(value), left + 76 + i * 25, top + 114, 23, CARD,
                    () -> input.setText(Integer.toString(value)));
        }
        button(context, mx, my, "Всё", left + 126, top + 114, 24, CARD,
                () -> input.setText(Integer.toString(Math.max(data.account, data.cash))));

        button(context, mx, my, "Положить", left + 8, top + 136, 70, 0xFF2E8B57, () -> {
            if (amount() > 0) command("absurd phone deposit " + amount());
        });
        button(context, mx, my, "Снять", left + 82, top + 136, 70, 0xFF8A6D2F, () -> {
            if (amount() > 0) command("absurd phone withdraw " + amount());
        });
        if (data.players.isEmpty()) {
            centered(context, "Переводить некому", left + W / 2, top + 164, SOFT);
            return;
        }
        int y = top + 158;
        for (int i = 0; i < Math.min(3, data.players.size()); i++) {
            String name = data.players.get(i);
            button(context, mx, my, "Перевести: " + name, left + 8, y, W - 16, CARD, () -> {
                if (amount() > 0) command("absurd phone transfer " + name + " " + amount());
            });
            y += 19;
        }
    }

    private void board(DrawContext context, int mx, int my) {
        cards(context, data.board, top + 34, top + H - 44, "Объявлений нет");
        button(context, mx, my, ">", left + W - 26, top + H - 38, 20, ACCENT, () -> {
            String value = input.getText().trim();
            if (!value.isEmpty()) {
                input.setText("");
                command("absurd phone post " + value);
            }
        });
    }

    private void shop(DrawContext context, int mx, int my) {
        String[] names = {"Звёздная пыль", "Лунная соль", "Радужная мука", "Пыль сомнения"};
        String[] items = {"star_dust", "moon_salt", "rainbow_flour", "doubt_dust"};
        int[] prices = {10, 18, 9, 11};
        text(context, "На счёте: " + data.account, left + 10, top + 36, GREEN);
        for (int i = 0; i < names.length; i++) {
            int number = i;
            int y = top + 50 + i * 38;
            round(context, left + 6, y, W - 12, 34, CARD);
            Identifier id = Identifier.of("dynamic_absurdity", "textures/item/" + items[i] + ".png");
            context.drawTexture(RenderPipelines.GUI_TEXTURED, id, left + 11, y + 9, 0, 0, 16, 16, 16, 16);
            text(context, names[i], left + 32, y + 5, WHITE);
            text(context, prices[i] + " мон.", left + 32, y + 20, SOFT);
            button(context, mx, my, "Купить", left + W - 52, y + 15, 42,
                    data.account >= prices[i] ? ACCENT : 0xFF55596A, () -> command("absurd phone order " + number));
        }
        centered(context, "Доставка 30 секунд", left + W / 2, top + 206, SOFT);
    }

    private void contacts(DrawContext context, int mx, int my) {
        if (data.players.isEmpty()) {
            centered(context, "Никого нет в сети", left + W / 2, top + 70, SOFT);
        }
        int y = top + 36;
        for (String name : data.players) {
            round(context, left + 6, y, W - 12, 20, CARD);
            text(context, textRenderer.trimToWidth(name, 90), left + 12, y + 6, WHITE);
            button(context, mx, my, "Звонок", left + W - 52, y + 2, 42, 0xFF2E8B57,
                    () -> command("absurd phone call " + name));
            y += 23;
        }
    }

    private void camera(DrawContext context, int mx, int my) {
        context.fill(left + 8, top + 38, left + W - 8, top + 170, 0xFF000000);
        int cx = left + W / 2;
        context.fill(cx - 12, top + 103, cx + 12, top + 104, 0x80FFFFFF);
        context.fill(cx, top + 92, cx + 1, top + 116, 0x80FFFFFF);
        centered(context, "Наведи на что-нибудь", cx, top + 150, SOFT);
        round(context, cx - 17, top + 180, 34, 34, WHITE);
        round(context, cx - 13, top + 184, 26, 26, inside(mx, my, cx - 17, top + 180, 34, 34) ? 0xFFE8404A : 0xFFCCCCCC);
        hits.add(new Hit(cx - 17, top + 180, 34, 34, () -> {
            command("absurd phone photo");
            ScreenFx.takePhoto();
            close();
        }));
    }

    private void tolik(DrawContext context, int mx, int my) {
        round(context, left + 6, top + 36, W - 12, 42, CARD);
        text(context, "Долг: " + data.debt, left + 12, top + 42, data.debt > 0 ? RED : GREEN);
        text(context, "Репутация: " + data.reputation, left + 12, top + 54, WHITE);
        text(context, "Розыск: " + (data.wanted > 0 ? "★".repeat(data.wanted) : "нет"), left + 12, top + 66,
                data.wanted > 0 ? RED : WHITE);
        button(context, mx, my, "Погасить долг со счёта", left + 8, top + 84, W - 16, ACCENT,
                () -> command("absurd phone repay"));
        button(context, mx, my, "Откупиться (" + data.wanted * 20 + " нал.)", left + 8, top + 104, W - 16,
                data.wanted > 0 ? 0xFF8A2F3B : 0xFF55596A, () -> command("absurd bribe"));

        text(context, "Поручение:", left + 10, top + 130, SOFT);
        String job = data.job.isEmpty() ? "Нет. Найди Толика у деревни." : data.job;
        int y = top + 142;
        for (OrderedText line : textRenderer.wrapLines(Text.literal(job), W - 20)) {
            context.drawTextWithShadow(textRenderer, line, left + 10, y, WHITE);
            y += 10;
        }
        button(context, mx, my, "Взять / сдать (рядом)", left + 8, top + 190, W - 16, CARD,
                () -> command("absurd job"));
    }

    private void sellButton(DrawContext context, int mx, int my, int y, String command) {
        button(context, mx, my, confirmSell ? "Точно продать?" : "Продать за полцены", left + 8, y, W - 16,
                0xFF8A2F3B, () -> {
                    if (confirmSell) command(command);
                    confirmSell = !confirmSell;
                });
    }

    private void business(DrawContext context, int mx, int my) {
        text(context, "На счёте: " + data.account, left + 10, top + 34, GREEN);
        int type = data.bizType;
        if (type < 0 || type >= Business.NAMES.length) {
            for (int i = 0; i < Business.NAMES.length; i++) {
                int number = i;
                int y = top + 46 + i * 39;
                round(context, left + 6, y, W - 12, 36, CARD);
                text(context, textRenderer.trimToWidth(Business.NAMES[i], W - 22), left + 11, y + 5, WHITE);
                text(context, Business.PRICES[i] + " мон.", left + 11, y + 22, SOFT);
                button(context, mx, my, "Открыть", left + W - 54, y + 17, 44,
                        data.account >= Business.PRICES[i] ? ACCENT : 0xFF55596A, () -> {
                            command("absurd phone biz buy" + number);
                            close();
                        });
            }
            centered(context, "Только у деревни, 7×5", left + W / 2, top + 206, SOFT);
            return;
        }
        round(context, left + 6, top + 45, W - 12, 75, CARD);
        int x = left + 10;
        text(context, textRenderer.trimToWidth(Business.NAMES[type], 108), x, top + 48, WHITE);
        text(context, "ур." + data.bizLevel, left + W - 30, top + 48, SOFT);
        text(context, data.bizBroken ? "Закрыто: нужен ремонт" : data.bizX + " " + data.bizY + " " + data.bizZ,
                x, top + 58, data.bizBroken ? RED : SOFT);
        text(context, "Товар: " + data.bizStock + "/" + Business.capacity(data.bizLevel), x, top + 68,
                data.bizStock == 0 ? RED : WHITE);
        text(context, "Касса: " + data.bizTill + "  Штат: " + data.bizStaff, x, top + 78, GREEN);
        text(context, "Сегодня: " + data.bizSales + " прод., " + data.bizRevenue, x, top + 88, WHITE);
        text(context, "Вчера: +" + data.bizLastRevenue + " / -" + data.bizLastCosts, x, top + 98, SOFT);
        int daily = Business.RENT[type] + Business.WAGE * data.bizStaff;
        text(context, "Расходы в день: " + daily, x, top + 108, SOFT);

        int half = (W - 20) / 2;
        int second = left + 12 + half;
        button(context, mx, my, "Забрать кассу", left + 8, top + 124, W - 16, 0xFF2E8B57,
                () -> command("absurd phone biz collect"));
        button(context, mx, my, "Товар (" + Business.STOCK_PRICES[type] + ")", left + 8, top + 143, W - 16,
                ACCENT, () -> command("absurd phone biz restock"));
        int price = Math.max(0, Math.min(2, data.bizPrice));
        button(context, mx, my, "Цены: " + Business.PRICE_NAMES[price], left + 8, top + 162, W - 16, CARD,
                () -> command("absurd phone biz price"));
        button(context, mx, my, "Нанять", left + 8, top + 181, half, CARD, () -> command("absurd phone biz hire"));
        button(context, mx, my, "Уволить", second, top + 181, half, CARD, () -> command("absurd phone biz fire"));
        if (data.bizBroken) {
            button(context, mx, my, "Чинить " + Business.repairPrice(type), left + 8, top + 200, half, 0xFF8A6D2F,
                    () -> command("absurd phone biz repair"));
        } else if (data.bizLevel < 3) {
            button(context, mx, my, "Ур. " + Business.upgradePrice(type, data.bizLevel), left + 8, top + 200, half,
                    ACCENT, () -> command("absurd phone biz upgrade"));
        }
        button(context, mx, my, confirmSell ? "Точно?" : "Продать", second, top + 200, half, 0xFF8A2F3B, () -> {
            if (confirmSell) command("absurd phone biz sell");
            confirmSell = !confirmSell;
        });
    }

    private void house(DrawContext context, int mx, int my) {
        text(context, "На счёте: " + data.account, left + 10, top + 36, GREEN);
        Identifier id = Identifier.of("dynamic_absurdity", "textures/gui/phone/house.png");
        context.drawTexture(RenderPipelines.GUI_TEXTURED, id, left + W / 2 - 16, top + 52, 0, 0, 32, 32, 32, 32);
        if (!data.house) {
            centered(context, "Домик 5×5", left + W / 2, top + 92, WHITE);
            centered(context, Housing.PRICE + " монет", left + W / 2, top + 104, SOFT);
            centered(context, "Встань перед ровной", left + W / 2, top + 124, SOFT);
            centered(context, "пустой площадкой", left + W / 2, top + 135, SOFT);
            button(context, mx, my, "Купить и построить", left + 8, top + 156, W - 16,
                    data.account >= Housing.PRICE ? ACCENT : 0xFF55596A, () -> {
                        command("absurd phone house buy");
                        close();
                    });
            return;
        }
        centered(context, "Твой дом", left + W / 2, top + 92, WHITE);
        centered(context, data.houseX + " " + data.houseY + " " + data.houseZ, left + W / 2, top + 104, SOFT);
        button(context, mx, my, "Такси домой (" + Housing.TAXI + ")", left + 8, top + 128, W - 16, ACCENT, () -> {
            command("absurd phone house taxi");
            close();
        });
        sellButton(context, mx, my, top + 190, "absurd phone house sell");
    }

    private void gallery(DrawContext context, int mx, int my) {
        centered(context, "Снимки лежат в папке", left + W / 2, top + 80, SOFT);
        centered(context, "screenshots", left + W / 2, top + 92, WHITE);
        button(context, mx, my, "Открыть папку", left + 24, top + 120, W - 48, ACCENT, () -> {
            if (client != null) Util.getOperatingSystem().open(new File(client.runDirectory, "screenshots"));
        });
    }

    private void settings(DrawContext context, int mx, int my) {
        text(context, "Искажения экрана", left + 10, top + 40, WHITE);
        String[] labels = {"Выключены", "Слабые", "Обычные"};
        for (int i = 0; i < labels.length; i++) {
            int level = i;
            button(context, mx, my, labels[i], left + 8, top + 56 + i * 20, W - 16,
                    ScreenFx.level() == i ? ACCENT : CARD, () -> ScreenFx.setLevel(level));
        }
    }

    // ---------- ввод ----------

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() == 0) {
            // С конца: верхние элементы добавлены последними
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit hit = hits.get(i);
                if (inside(click.x(), click.y(), hit.x(), hit.y(), hit.w(), hit.h())) {
                    hit.action().run();
                    return true;
                }
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        scroll = Math.max(0, scroll - (int) Math.signum(vertical));
        return true;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        // Фон телефона рисуется в render
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}

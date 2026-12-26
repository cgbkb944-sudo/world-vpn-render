package com.world.controlcenter;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

public class MainActivity extends Activity {
    private final int bg = Color.rgb(7, 14, 28), panel = Color.rgb(14, 27, 47), cyan = Color.rgb(35, 220, 210), muted = Color.rgb(145, 164, 184);
    private LinearLayout root, content;
    private TextView sectionTitle;
    @Override public void onCreate(Bundle b) { super.onCreate(b); getWindow().setStatusBarColor(bg); getWindow().setNavigationBarColor(bg); showHome(); }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(radius); d.setStroke(1, Color.rgb(30, 66, 87)); return d;
    }
    private TextView text(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD); return t;
    }
    private LinearLayout column() { LinearLayout l = new LinearLayout(this); l.setOrientation(1); return l; }
    private void base(String title) {
        root = column(); root.setBackgroundColor(bg); root.setPadding(20, 24, 20, 18);
        ScrollView scroll = new ScrollView(this); content = column(); content.setPadding(0,0,0,20);
        scroll.addView(content); root.addView(scroll, new LinearLayout.LayoutParams(-1,0,1));
        sectionTitle = text(title, 25, Color.WHITE, true); content.addView(sectionTitle);
        TextView sub = text("ЕДИНЫЙ ЦЕНТР УПРАВЛЕНИЯ", 10, cyan, true); sub.setPadding(0,5,0,18); content.addView(sub);
        setContentView(root);
        LinearLayout nav = new LinearLayout(this); nav.setGravity(Gravity.CENTER); nav.setPadding(0,10,0,0);
        nav.addView(navButton("Главная", this::showHome)); nav.addView(navButton("SHOP", () -> showModule("WORLD TG SHOP")));
        nav.addView(navButton("VPN", () -> showModule("WORLD VPN"))); root.addView(nav);
    }
    private Button navButton(String label, Runnable action) {
        Button b = new Button(this); b.setText(label); b.setTextSize(11); b.setTextColor(cyan); b.setAllCaps(false);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(panel)); b.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0,52,1); p.setMargins(3,0,3,0); b.setLayoutParams(p); return b;
    }
    private void card(String title, String detail) {
        LinearLayout c = column(); c.setBackground(shape(panel,22)); c.setPadding(16,14,16,14);
        TextView h = text(title,16,Color.WHITE,true); c.addView(h);
        TextView d = text(detail,12,muted,false); d.setPadding(0,7,0,0); c.addView(d);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1,-2); p.setMargins(0,0,0,12); content.addView(c,p);
    }
    private void action(String label) {
        Button b = new Button(this); b.setText(label + " · API НЕ ПОДКЛЮЧЕНО"); b.setTextSize(11); b.setAllCaps(false);
        b.setTextColor(muted); b.setEnabled(false); b.setBackground(shape(Color.rgb(20,34,52),18));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1,52); p.setMargins(0,0,0,9); content.addView(b,p);
    }
    private void showHome() {
        base("WORLD CONTROL");
        card("WORLD TG SHOP","Управление магазином, пользователями, заказами и платежами.");
        card("WORLD VPN","Испания · Германия · ключи · подписки · серверы.");
        card("Защита","Административные команды будут доступны только после серверной авторизации владельца.");
        card("Статус сборки","Предварительная версия интерфейса. Связь с боевыми API ещё не настроена.");
        action("Проверить сервисы"); action("Открыть журнал событий");
    }
    private void showModule(String name) {
        base(name);
        if (name.contains("SHOP")) {
            card("Пользователи","Поиск по Telegram ID, блокировка, роли и история.");
            card("Финансы","Баланс, пополнения, переводы, комиссии и отчёты.");
            card("Маркетплейс","Товары, продавцы, заявки, заказы и возвраты.");
            card("Платежи и поддержка","Платёжные методы, обращения и эскалации.");
            action("Пользователи"); action("Баланс и операции"); action("Заказы"); action("Управление товарами"); action("Поддержка");
        } else {
            card("Серверы","Испания и Германия: доступность, нагрузка и ошибки.");
            card("VPN-ключи","Создание, просмотр, продление и отключение.");
            card("Подписки","Тарифы на 1, 3, 6 и 12 месяцев, блокировки и тесты.");
            card("Продажи и аудит","Выручка, выдачи, журнал команд и уведомления.");
            action("Состояние серверов"); action("Управление ключами"); action("Пользователи и подписки"); action("Тарифы и лимиты"); action("Журнал действий");
        }
        card("Подключение не выполнено","Кнопки намеренно отключены до создания защищённого API. Это предотвращает ложные команды и случайное изменение рабочих баз.");
    }
}

package com.world.controlcenter;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    private static final String SHOP="https://world-tg-admin.worldtgshop.workers.dev";
    private static final String VPN="https://world-vpn-render.onrender.com";
    private final int BG=Color.rgb(6,15,28), PANEL=Color.rgb(13,31,49), CYAN=Color.rgb(67,220,210), MUTED=Color.rgb(145,169,188), WHITE=Color.WHITE;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private String sessionCookie="";
    private LinearLayout root,body,nav;
    private String current="overview",email="",currentRole="owner";
    private boolean busy=false,loggedIn=false;
    private final Map<String,String> labels=new LinkedHashMap<>();
    @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);labels.put("overview","Обзор");labels.put("orders","Заказы");labels.put("users","Пользователи");labels.put("staff","Сотрудники");labels.put("products","Каталог");labels.put("finance","Финансы");labels.put("support","Поддержка");labels.put("sellers","Продавцы");labels.put("activity","Журнал");labels.put("servers","Сервисы");showHome("гость");}
    private int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
    private GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);d.setStroke(dp(1),Color.rgb(31,67,88));return d;}
    private TextView txt(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    private LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
    private void shell(String title){
        root=col();root.setBackgroundColor(BG);root.setPadding(dp(16),dp(18),dp(16),dp(12));
        ScrollView sc=new ScrollView(this);sc.setFillViewport(false);body=col();body.setPadding(0,0,0,dp(20));sc.addView(body);root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
        body.addView(txt("WORLD CONTROL CENTER",11,CYAN,true));TextView h=txt(title,24,WHITE,true);h.setPadding(0,dp(5),0,dp(14));body.addView(h);
        nav=new LinearLayout(this);nav.setGravity(Gravity.CENTER);nav.setPadding(0,dp(8),0,0);nav.setOrientation(LinearLayout.HORIZONTAL);
        Button home=btn("Главная",()->showHome(currentRole));Button shop=btn("SHOP",()->showShop());Button vpn=btn("VPN",()->showVpn());
        for(Button item:new Button[]{home,shop,vpn}){LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(0,dp(48),1);np.setMargins(dp(3),0,dp(3),0);nav.addView(item,np);}
        root.addView(nav);setContentView(root);
    }
    private Button btn(String label,Runnable r){Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextSize(14);b.setTextColor(CYAN);b.setGravity(Gravity.CENTER);b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));b.setMinWidth(0);b.setPadding(dp(10),dp(8),dp(10),dp(8));b.setBackground(shape(PANEL,dp(12)));b.setOnClickListener(v->r.run());return b;}
    private void card(String title,String detail){LinearLayout c=col();c.setPadding(dp(14),dp(12),dp(14),dp(12));c.setBackground(shape(PANEL,dp(18)));c.addView(txt(title,15,WHITE,true));TextView d=txt(detail,12,MUTED,false);d.setPadding(0,dp(6),0,0);c.addView(d);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,0,0,dp(10));body.addView(c,p);}
    private void addAction(String label,Runnable r){Button b=btn(label,r);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(52));p.setMargins(0,0,0,dp(8));body.addView(b,p);}
    private void requireLogin(Runnable afterLogin){
        if(loggedIn){afterLogin.run();return;}
        EditText e=new EditText(this);e.setSingleLine(true);e.setHint("Почта владельца");e.setInputType(33);
        EditText p=new EditText(this);p.setSingleLine(true);p.setHint("Пароль панели");p.setInputType(129);
        LinearLayout form=col();form.setPadding(dp(8),dp(4),dp(8),dp(4));form.addView(e);form.addView(p);
        TextView note=txt("Вход проверяется сервером. Пароль не сохраняется в приложении.",12,MUTED,false);form.addView(note);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Подтверждение администратора").setView(form).setNegativeButton("Отмена",null).setPositiveButton("Войти",null).create();
        dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(w->{
            if(busy)return;String em=e.getText().toString().trim(),pw=p.getText().toString();
            if(em.isEmpty()||pw.isEmpty()){note.setText("Заполни почту и пароль.");return;}
            busy=true;dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);note.setText("Проверяем доступ…");
            io.execute(()->{try{JSONObject data=new JSONObject();data.put("email",em);data.put("password",pw);request(SHOP,"/api/login","POST",data);JSONObject me=request(SHOP,"/api/session","GET",null);
                runOnUiThread(()->{busy=false;email=em;loggedIn=true;currentRole=me.optString("role","owner");dialog.dismiss();afterLogin.run();});
            }catch(Exception ex){runOnUiThread(()->{busy=false;dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);note.setText("Не удалось войти: "+message(ex));});}});
        }));
        dialog.show();
    }
    private void showHome(String role){
        shell("Центр управления");
        card("Единая панель WORLD","Выбери проект или нужный раздел. Административные действия защищены серверной авторизацией.");
        Button shop=btn("WORLD TG SHOP  ·  МАГАЗИН",()->requireLogin(()->showShop()));
        shop.setTextSize(16);shop.setTypeface(Typeface.DEFAULT,Typeface.BOLD);shop.setTextColor(BG);shop.setBackground(shape(CYAN,dp(14)));
        LinearLayout.LayoutParams big=new LinearLayout.LayoutParams(-1,dp(72));big.setMargins(0,dp(4),0,dp(12));body.addView(shop,big);
        Button vpn=btn("WORLD VPN  ·  СЕРВЕРЫ",()->showVpn());
        vpn.setTextSize(16);vpn.setTypeface(Typeface.DEFAULT,Typeface.BOLD);vpn.setTextColor(WHITE);vpn.setBackground(shape(Color.rgb(22,67,86),dp(14)));
        LinearLayout.LayoutParams big2=new LinearLayout.LayoutParams(-1,dp(72));big2.setMargins(0,0,0,dp(16));body.addView(vpn,big2);
        card("БЫСТРЫЙ ДОСТУП","Разделы магазина открываются после подтверждения прав администратора.");
        addAction("ЗАКАЗЫ И ПРОДАЖИ",()->requireLogin(()->load("orders")));
        addAction("ПОЛЬЗОВАТЕЛИ",()->requireLogin(()->load("users")));
        addAction("ФИНАНСЫ И ПЛАТЕЖИ",()->requireLogin(()->load("finance")));
        addAction("ТОВАРЫ И КАТАЛОГ",()->requireLogin(()->load("products")));
        addAction("ПРОДАВЦЫ И СОТРУДНИКИ",()->requireLogin(()->load("sellers")));
        addAction("ПОДДЕРЖКА",()->requireLogin(()->load("support")));
        addAction("ЖУРНАЛ ДЕЙСТВИЙ",()->requireLogin(()->load("activity")));
        if(loggedIn)addAction("ВЫЙТИ ИЗ АККАУНТА",()->logout());
    }
    private void footer(String title){addAction("← Главная",()->showHome("owner"));addAction("↻ Обновить",()->load(title));}
    private void showShop(){if(!loggedIn){requireLogin(()->showShop());return;}shell("WORLD TG SHOP");card("Администрирование магазина","Данные загружаются напрямую из защищённого Worker API. Доступ зависит от роли аккаунта.");for(String key:labels.keySet())addAction(labels.get(key),()->load(key));addAction("← Главная",()->showHome("owner"));load("overview");}
    private void showVpn(){shell("WORLD VPN");card("Региональные серверы","Испания и Германия. Токены панелей остаются на сервере и не попадают в APK.");TextView status=txt("Загружаем состояние…",12,MUTED,false);body.addView(status);addAction("Проверить VPN API",()->vpnStatus(status));addAction("← Главная",()->showHome("owner"));vpnStatus(status);}
    private void vpnStatus(TextView status){status.setText("Проверяем…");io.execute(()->{try{JSONObject health=request(VPN,"/health","GET",null);JSONArray regions=requestArray(VPN,"/api/regions");StringBuilder s=new StringBuilder("API: ").append(health.optBoolean("ok")?"доступен":"ошибка").append("\nБаза VPN: ").append(health.optString("database","неизвестно"));for(int i=0;i<regions.length();i++){JSONObject x=regions.getJSONObject(i);s.append("\n").append(x.optString("name")).append(": ").append(x.optBoolean("configured")?"настроен":"не настроен");}runOnUiThread(()->status.setText(s.toString()));}catch(Exception ex){runOnUiThread(()->status.setText("Ошибка проверки: "+message(ex)));}});}
    private void load(String section){if(!loggedIn){requireLogin(()->load(section));return;}current=section;shell("WORLD TG SHOP · "+labels.getOrDefault(section,section));for(String key:labels.keySet())addAction(labels.get(key),()->load(key));addAction("WORLD VPN",()->showVpn());TextView state=txt("Загрузка данных…",12,MUTED,false);body.addView(state);addAction("← Главная",()->showHome("owner"));io.execute(()->{try{Object data=requestAny(SHOP,"/api/"+section,"GET",null);JSONObject sellerData=null;if(section.equals("finance")){Object sd=requestAny(SHOP,"/api/sellers","GET",null);if(sd instanceof JSONObject)sellerData=(JSONObject)sd;}JSONObject finalSellerData=sellerData;runOnUiThread(()->{state.setText("Данные обновлены");if(section.equals("finance")&&data instanceof JSONObject)renderFinance((JSONObject)data,finalSellerData);else renderData(section,data);});}catch(Exception ex){runOnUiThread(()->state.setText("Не удалось загрузить: "+message(ex)));}});}
    private void renderData(String section,Object data){
        if(data instanceof JSONObject){JSONObject o=(JSONObject)data;if(section.equals("overview")){JSONObject stats=o.optJSONObject("stats");if(stats!=null){Iterator<String> it=stats.keys();while(it.hasNext()){String k=it.next();card(k,format(stats.opt(k)));}}JSONArray orders=o.optJSONArray("orders");if(orders!=null)renderArray("Последние заказы",orders,section);}else if(section.equals("finance")){Iterator<String> it=o.keys();while(it.hasNext()){String k=it.next();Object v=o.opt(k);if(v instanceof JSONArray)renderArray(k,(JSONArray)v,section);else card(k,format(v));}}else if(section.equals("sellers")){Iterator<String> it=o.keys();while(it.hasNext()){String k=it.next();Object v=o.opt(k);if(v instanceof JSONArray)renderArray(k,(JSONArray)v,section);}}}
        else if(data instanceof JSONArray)renderArray(labels.getOrDefault(section,section),(JSONArray)data,section);
        addAction("↻ Обновить раздел",()->load(section));
    }
    private String providerName(String key){switch(key.toLowerCase(Locale.ROOT)){case "sbp":return "СБП";case "cryptobot":return "CryptoBot";case "crypto":return "Криптовалюта";case "telegram_stars":return "Telegram Stars";case "ton_usdt":return "TON / USDT";case "crystalpay":return "Crystal Pay";case "rollapay":return "RollaPay";default:return key;}}
    private String statusName(String key){switch(key.toLowerCase(Locale.ROOT)){case "paid":return "Оплачено";case "pending":return "Ожидает оплаты";case "expired":return "Истекло";case "failed":return "Ошибка";case "approved":return "Одобрено";case "processing":return "В обработке";case "completed":return "Выплачено";case "rejected":return "Отклонено";case "cancelled":return "Отменено";default:return key;}}
    private void renderFinance(JSONObject f,JSONObject sellerData){
        card("Оборот магазина",money(f.optDouble("turnover",0)));
        card("Доход владельца · комиссия",money(f.optDouble("commission",0)));
        card("Кошелёк магазина",money(f.optDouble("shopWallet",0)));
        card("Текущие балансы продавцов",money(f.optDouble("sellerBalances",0)));
        JSONArray sellers=sellerData==null?new JSONArray():sellerData.optJSONArray("sellers");
        double accrued=0; if(sellers!=null){for(int i=0;i<sellers.length();i++){JSONObject s=sellers.optJSONObject(i);if(s!=null)accrued+=s.optDouble("earned",0);}}
        card("Начислено продавцам по заказам",money(accrued));
        card("Важно","Комиссия владельца считается отдельно от заработка продавцов. Баланс продавца — сумма, доступная в системе сейчас, а не обязательно уже отправленная выплата.");
        card("Заработок продавцов","По каждому продавцу показаны продажи, комиссия магазина, заработок и текущая сумма к выводу.");
        if(sellers==null||sellers.length()==0)card("Продавцы","Нет данных о продавцах.");
        else for(int i=0;i<sellers.length();i++){JSONObject s=sellers.optJSONObject(i);if(s==null)continue;String name=s.optString("username","Продавец")+" · ID "+s.optString("telegram_id","—");String detail="Продаж: "+s.optInt("sales_count")+"\nОборот: "+money(s.optDouble("sales_total",0))+"\nКомиссия магазина: "+money(s.optDouble("commission",0))+"\nЗаработано продавцом: "+money(s.optDouble("earned",0))+"\nДоступно к выводу: "+money(s.optDouble("seller_balance",0));card(name,detail);}
        card("Поступления по платёжным системам","Сумма по каждому провайдеру разделена по статусам. Истёкшие и неуспешные платежи не считаются полученными деньгами.");
        JSONArray payments=f.optJSONArray("payments");if(payments==null||payments.length()==0)card("Платежи","Нет платёжных операций.");
        else for(int i=0;i<payments.length();i++){JSONObject p=payments.optJSONObject(i);if(p==null)continue;String detail="Статус: "+statusName(p.optString("status"))+"\nКоличество: "+p.optInt("count")+"\nСумма: "+money(p.optDouble("amount",0));card(providerName(p.optString("provider")),detail);}
        card("Заявки на вывод продавцов","Здесь отображаются сумма к выплате, продавец, выбранная платёжная система и реквизиты, если сервер их передаёт.");
        JSONArray withdrawals=f.optJSONArray("withdrawals");if(withdrawals==null||withdrawals.length()==0)card("Заявок на вывод пока нет","Когда продавец создаст заявку, она появится здесь.");
        else for(int i=0;i<withdrawals.length();i++){JSONObject w=withdrawals.optJSONObject(i);if(w==null)continue;String detail="Сумма к выплате: "+money(w.optDouble("amount",0))+"\nПлатёжная система продавца: "+providerName(w.optString("method","не указана"))+"\nСтатус: "+statusName(w.optString("status"))+"\nДата заявки: "+w.optString("created_at","—");if(w.has("payout_details"))detail+="\nРеквизиты: "+format(w.opt("payout_details"));else detail+="\nРеквизиты: сервер пока не передаёт их в API.";card("Выплата #"+w.optInt("id")+" · "+w.optString("username","Продавец"),detail);}
    }
    private String money(double n){return String.format(Locale.US,"%.2f ₽",n);}
    private void renderArray(String title,JSONArray a,String section){card(title,"Записей: "+a.length());ArrayList<JSONObject> rows=new ArrayList<>();for(int i=0;i<a.length();i++){JSONObject x=a.optJSONObject(i);if(x!=null)rows.add(x);}if(section.equals("orders")){Collections.sort(rows,(x,y)->{String ax=x.optString("created_at",""),ay=y.optString("created_at","");int cmp=ax.compareTo(ay);if(cmp!=0)return cmp;return Integer.compare(x.optInt("id"),y.optInt("id"));});}for(int i=0;i<rows.size();i++){JSONObject row=rows.get(i);StringBuilder b=new StringBuilder();Iterator<String> it=row.keys();while(it.hasNext()){String k=it.next();Object v=row.opt(k);if(v==null||v==JSONObject.NULL)continue;if(b.length()>0)b.append("\n");b.append(k).append(": ").append(format(v));}card("#"+(i+1),b.toString());if(section.equals("orders")&&row.has("id")){int id=row.optInt("id");String st=row.optString("status");if(Arrays.asList("paid","processing","delivered","disputed").contains(st))addAction("Изменить этап заказа #"+id,()->chooseOrderStatus(id));}}}
    private void chooseOrderStatus(int id){String[] statuses={"В работу","Выдан покупателю","Выполнен","Спор"};String[] values={"processing","delivered","completed","disputed"};new AlertDialog.Builder(this).setTitle("Заказ #"+id).setItems(statuses,(d,w)->new AlertDialog.Builder(this).setMessage("Изменить статус заказа? Денежные операции этим действием не выполняются.").setNegativeButton("Отмена",null).setPositiveButton("Подтвердить",(x,y)->updateOrder(id,values[w])).show()).setNegativeButton("Отмена",null).show();}
    private void updateOrder(int id,String status){io.execute(()->{try{JSONObject b=new JSONObject();b.put("status",status);request(SHOP,"/api/orders/"+id+"/status","POST",b);runOnUiThread(()->load("orders"));}catch(Exception ex){runOnUiThread(()->new AlertDialog.Builder(this).setMessage(message(ex)).setPositiveButton("OK",null).show());}});}
    private void logout(){io.execute(()->{try{request(SHOP,"/api/logout","POST",new JSONObject());}catch(Exception ignored){}sessionCookie="";runOnUiThread(()->{loggedIn=false;showHome("гость");});});}
    private JSONObject request(String base,String path,String method,JSONObject body)throws Exception{Object o=requestAny(base,path,method,body);if(o instanceof JSONObject)return (JSONObject)o;throw new Exception("Сервер вернул неожиданный формат.");}
    private JSONArray requestArray(String base,String path)throws Exception{Object o=requestAny(base,path,"GET",null);if(o instanceof JSONArray)return (JSONArray)o;throw new Exception("Сервер вернул неожиданный формат.");}
    private Object requestAny(String base,String path,String method,JSONObject body)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(base+path).openConnection();c.setRequestMethod(method);c.setConnectTimeout(15000);c.setReadTimeout(20000);c.setRequestProperty("Accept","application/json");c.setRequestProperty("Content-Type","application/json");c.setUseCaches(false);if(base.equals(SHOP)&&!sessionCookie.isEmpty())c.setRequestProperty("Cookie",sessionCookie);
        if(body!=null){c.setDoOutput(true);try(OutputStream out=c.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}}
        int code=c.getResponseCode();if(base.equals(SHOP)){String setCookie=c.getHeaderField("Set-Cookie");if(setCookie!=null&&!setCookie.isEmpty()){int cut=setCookie.indexOf(';');sessionCookie=cut>=0?setCookie.substring(0,cut):setCookie;}}InputStream in=code>=200&&code<300?c.getInputStream():c.getErrorStream();ByteArrayOutputStream bytes=new ByteArrayOutputStream();if(in!=null){byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1)bytes.write(buf,0,n);}String text=bytes.toString("UTF-8");c.disconnect();
        if(code<200||code>=300){String err="HTTP "+code;try{err=new JSONObject(text).optString("error",err);}catch(Exception ignored){}throw new Exception(err);}
        String trimmed=text.trim();if(trimmed.startsWith("["))return new JSONArray(trimmed);if(trimmed.startsWith("{"))return new JSONObject(trimmed);throw new Exception("Ответ сервера не JSON (HTTP "+code+").");
    }
    private String format(Object v){if(v==null||v==JSONObject.NULL)return "—";if(v instanceof JSONObject)return ((JSONObject)v).toString();if(v instanceof JSONArray)return "Записей: "+((JSONArray)v).length();return String.valueOf(v);}
    private String message(Exception e){String m=e.getMessage();return m==null?"Неизвестная ошибка":m;}
    @Override protected void onDestroy(){super.onDestroy();io.shutdownNow();}
}

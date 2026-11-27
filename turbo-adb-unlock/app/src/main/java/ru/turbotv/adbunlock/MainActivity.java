package ru.turbotv.adbunlock;

import android.app.Activity;
import android.content.pm.PackageManager;
import rikka.shizuku.Shizuku;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.concurrent.TimeUnit;

public class MainActivity extends Activity {
    private static final int BACK=0xff0B1020, PANEL=0xff192441, WHITE=0xffF5F8FF, SOFT=0xffA6B7DA;
    private TextView result, state, rootState, shizukuState;
    private final Shizuku.OnBinderReceivedListener binderReceived = () -> updateShizukuStatus();
    private final Shizuku.OnBinderDeadListener binderDead = () -> updateShizukuStatus();
    private final Shizuku.OnRequestPermissionResultListener permissionResult =
        (requestCode, grantResult) -> {
            if(requestCode == 701) {
                updateShizukuStatus();
                result.setText(grantResult == PackageManager.PERMISSION_GRANTED
                    ? "Shizuku разрешён. Проверка UID покажет доступные системные полномочия."
                    : "Разрешение Shizuku отклонено. Системные настройки не изменены.");
            }
        };
    private final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(BACK);
        getWindow().setNavigationBarColor(BACK);
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout content=new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(22),dp(22),dp(22),dp(28));
        content.setBackgroundColor(BACK);
        scroll.addView(content);
        TextView title=label("◈  TURBO ADB UNLOCK",27,WHITE,true);
        content.addView(title);
        TextView subtitle=label("Диагностика ADB для Android TV • v0.1",14,SOFT,false);
        add(content,subtitle,10);
        LinearLayout box=panel();
        add(content,box,22);
        add(box,label("Состояние приставки",20,WHITE,true),0);
        state=label("ADB 127.0.0.1:5555 — проверка не выполнена",16,WHITE,false);
        add(box,state,14);
        rootState=label("Root — не проверен",16,SOFT,false);
        add(box,rootState,12);
        shizukuState=label("Shizuku — проверка не выполнена",16,SOFT,false);
        add(box,shizukuState,12);
        button(content,"Проверить Shizuku",()->updateShizukuStatus(),false);
        button(content,"Запросить разрешение Shizuku",()->requestShizuku(),true);
        button(content,"Проверить уровень полномочий Shizuku",()->checkShizukuUid(),false);
        button(content,"Включить порт 5555 через Shizuku",()->confirmShizukuPort(true),true);
        button(content,"Закрыть порт 5555 через Shizuku",()->confirmShizukuPort(false),false);
        button(content,"Проверить порт 5555",()->checkPort(),false);
        button(content,"Проверить root (может появиться запрос)",()->checkRoot(),false);
        button(content,"Диагностика прошивки и процессора",()->diagnose(),false);
        button(content,"Открыть настройки разработчика",()->settings(),false);
        LinearLayout notes=panel();add(content,notes,20);
        add(notes,label("Важно",19,WHITE,true),0);
        add(notes,label("Приложение не выдаёт себе root-права. Управление ADB возможно только если система уже предоставляет root и вы разрешили его использование. Открытый порт 5555 может быть доступен устройствам в той же сети. Не включайте его в недоверенной сети и выключайте после работы.",14,SOFT,false),12);
        LinearLayout out=panel();add(content,out,16);
        add(out,label("Результат",18,WHITE,true),0);
        result=label("Готово к проверке.",14,SOFT,false);add(out,result,10);
        setContentView(scroll);
        try {
            Shizuku.addBinderReceivedListenerSticky(binderReceived);
            Shizuku.addBinderDeadListener(binderDead);
            Shizuku.addRequestPermissionResultListener(permissionResult);
        } catch(Throwable error) {
            result.setText("Shizuku API пока недоступен: "+error.getClass().getSimpleName());
        }
    }

    private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+0.5f);}
    private TextView label(String str,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(str);t.setTextColor(color);t.setTextSize(size);
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        return t;
    }
    private GradientDrawable background(int color,int r){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(r));return g;
    }
    private GradientDrawable accent(){
        GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff576FFF,0xff7848E7});
        g.setCornerRadius(dp(16));return g;
    }
    private LinearLayout panel(){
        LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(18),dp(18),dp(18),dp(18));c.setBackground(background(PANEL,18));return c;
    }
    private void add(LinearLayout c,View v,int margin){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(margin);
        c.addView(v,p);
    }
    private void button(LinearLayout c,String s,Runnable fn,boolean primary){
        TextView b=label(s,17,WHITE,true);
        b.setGravity(Gravity.CENTER);b.setPadding(dp(14),dp(13),dp(14),dp(13));
        b.setBackground(primary?accent():background(0xff2A3960,16));
        b.setOnClickListener(v->fn.run());
        b.setFocusable(true);
        add(c,b,12);
    }
    private boolean portOpen(int port){
        try(Socket sock=new Socket()){
            sock.connect(new InetSocketAddress("127.0.0.1",port),1200);
            return true;
        }catch(Exception e){return false;}
    }
    private void checkPort(){
        result.setText("Проверяем локальный порт...");
        new Thread(()->{
            boolean open=portOpen(5555);
            handler.post(()->{
                state.setText(open?"ADB 127.0.0.1:5555 — порт открыт":"ADB 127.0.0.1:5555 — порт закрыт");
                result.setText(open?"Соединение TCP установлено. Но это не доказывает успешную ADB-авторизацию.":"Подключение отклонено. Пока Turbo TV не сможет использовать 127.0.0.1:5555.");
            });
        }).start();
    }
    private static class CommandResult {
        int code;String output;
        CommandResult(int c,String o){code=c;output=o;}
    }
    private CommandResult executeSu(String commands){
        Process p=null;
        try{
            // Only predefined commands, invoked with explicit user interaction; never user-supplied shell commands.
            p=new ProcessBuilder("su","-c",commands).redirectErrorStream(true).start();
            if(!p.waitFor(12,TimeUnit.SECONDS)){
                p.destroyForcibly();return new CommandResult(-1,"Время ожидания root истекло.");
            }
            StringBuilder output=new StringBuilder();
            BufferedReader reader=new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line;
            while((line=reader.readLine())!=null&&output.length()<1500)output.append(line).append("\n");
            return new CommandResult(p.exitValue(),output.toString().trim());
        }catch(Exception e){
            return new CommandResult(-1,e.getClass().getSimpleName()+": "+e.getMessage());
        }finally{if(p!=null)p.destroy();}
    }
    private void diagnose(){
        result.setText("Считываем характеристики системы...");
        new Thread(()->{
            StringBuilder info = new StringBuilder();
            info.append("Версия Android (показано): ").append(android.os.Build.VERSION.RELEASE).append("\n");
            info.append("Реальный API SDK: ").append(android.os.Build.VERSION.SDK_INT).append("\n");
            info.append("Производитель: ").append(android.os.Build.MANUFACTURER).append("\n");
            info.append("Модель: ").append(android.os.Build.MODEL).append("\n");
            info.append("Плата: ").append(android.os.Build.BOARD).append("\n");
            info.append("Аппаратная платформа: ").append(android.os.Build.HARDWARE).append("\n");
            info.append("ABI: ").append(java.util.Arrays.toString(android.os.Build.SUPPORTED_ABIS)).append("\n");
            info.append("Ядро: ").append(System.getProperty("os.version", "нет данных")).append("\n");
            info.append("Сборка: ").append(android.os.Build.DISPLAY).append("\n");
            handler.post(()->result.setText(info.toString()));
        }).start();
    }
    private void updateShizukuStatus(){
        if(shizukuState==null)return;
        try {
            if(!Shizuku.pingBinder()){
                shizukuState.setText("Shizuku — служба не подключена");
                return;
            }
            boolean granted=Shizuku.checkSelfPermission()==PackageManager.PERMISSION_GRANTED;
            shizukuState.setText(granted?"Shizuku — подключён, разрешение есть":"Shizuku — запущен, требуется разрешение");
        }catch(Throwable t){
            shizukuState.setText("Shizuku — ошибка проверки: "+t.getClass().getSimpleName());
        }
    }
    private void requestShizuku(){
        try {
            if(!Shizuku.pingBinder()){
                result.setText("Shizuku не подключён. Откройте Shizuku и проверьте его статус.");
                return;
            }
            if(Shizuku.checkSelfPermission()==PackageManager.PERMISSION_GRANTED){
                result.setText("Разрешение Shizuku уже предоставлено.");
                updateShizukuStatus();
                return;
            }
            Shizuku.requestPermission(701);
            result.setText("Ожидание ответа в Shizuku...");
        }catch(Throwable t){
            result.setText("Ошибка запроса Shizuku: "+t.getClass().getSimpleName()+" "+t.getMessage());
        }
    }
    private void checkShizukuUid(){
        try {
            if(!Shizuku.pingBinder()){
                result.setText("Служба Shizuku недоступна.");
                return;
            }
            if(Shizuku.checkSelfPermission()!=PackageManager.PERMISSION_GRANTED){
                result.setText("Сначала предоставьте разрешение Shizuku.");
                return;
            }
            int uid=Shizuku.getUid();
            String context=Shizuku.getSELinuxContext();
            result.setText("Shizuku UID: "+uid+
                (uid==0?" (root)":uid==2000?" (shell/ADB)":" (другой пользователь)")+
                "\nSELinux: "+context+
                "\nЭто диагностика. Разрешение Shizuku не открывает автоматически ADB-порт 5555.");
        }catch(Throwable t){
            result.setText("Ошибка Shizuku: "+t.getClass().getSimpleName()+" "+t.getMessage());
        }
    }
    @Override protected void onDestroy(){
        try{
            Shizuku.removeBinderReceivedListener(binderReceived);
            Shizuku.removeBinderDeadListener(binderDead);
            Shizuku.removeRequestPermissionResultListener(permissionResult);
        }catch(Throwable ignored){}
        super.onDestroy();
    }

    private boolean shizukuReady(){
        try{
            if(!Shizuku.pingBinder())return false;
            if(Shizuku.checkSelfPermission()!=PackageManager.PERMISSION_GRANTED)return false;
            return Shizuku.getUid()==0;
        }catch(Throwable e){return false;}
    }
    private void confirmShizukuPort(boolean enable) {
        if(!shizukuReady()){
            result.setText("Для этого действия Shizuku должен быть подключён, разрешён и иметь UID 0 (root).");
            return;
        }
        String title=enable?"Включить ADB на порту 5555?":"Отключить сетевой ADB?";
        String explanation=enable
          ?"ADB может стать доступен другим устройствам в домашней сети. Выполняйте это действие только в доверенной сети. Вы сможете закрыть порт кнопкой ниже."
          :"Приложение остановит сетевой ADB и вернёт USB-режим отладки, если прошивка разрешает управление adbd.";
        new AlertDialog.Builder(this).setTitle(title).setMessage(explanation)
          .setNegativeButton("Отмена",null)
          .setPositiveButton(enable?"Включить":"Отключить",(d,w)->changePort(enable)).show();
    }
    private CommandResult shizukuExec(String[] args) {
        try {
            // API 13.5 still supports newProcess internally. This is a compatibility shim,
            // not an arbitrary command execution UI.
            java.lang.reflect.Method start=Shizuku.class.getDeclaredMethod(
                "newProcess",String[].class,String[].class,String.class);
            start.setAccessible(true);
            Process p=(Process)start.invoke(null,args,null,null);
            if(!p.waitFor(12,TimeUnit.SECONDS)){
                p.destroyForcibly();
                return new CommandResult(-1,"Превышено время ожидания.");
            }
            StringBuilder output=new StringBuilder();
            try(BufferedReader rd=new BufferedReader(new InputStreamReader(p.getInputStream()))){
                String line;
                while((line=rd.readLine())!=null&&output.length()<1800)
                    output.append(line).append("\n");
            }
            try(BufferedReader rd=new BufferedReader(new InputStreamReader(p.getErrorStream()))){
                String line;
                while((line=rd.readLine())!=null&&output.length()<1800)
                    output.append(line).append("\n");
            }
            return new CommandResult(p.exitValue(),output.toString().trim());
        }catch(Throwable e){
            return new CommandResult(-1,"Shizuku API: "+e.getClass().getSimpleName()+" "+e.getMessage());
        }
    }
    private void changePort(boolean enable) {
        result.setText(enable?"Включение ADB через Shizuku…":"Отключение ADB через Shizuku…");
        new Thread(()->{
            if(!shizukuReady()){
                handler.post(()->result.setText("Shizuku недоступен либо не имеет root-доступа."));
                return;
            }
            String cmd=enable
                ?"setprop service.adb.tcp.port 5555 && stop adbd && start adbd && getprop service.adb.tcp.port"
                :"setprop service.adb.tcp.port -1 && stop adbd && start adbd && getprop service.adb.tcp.port";
            CommandResult command=shizukuExec(new String[]{"/system/bin/sh","-c",cmd});
            try{Thread.sleep(1200);}catch(InterruptedException ignored){}
            boolean port=portOpen(5555);
            handler.post(()->{
                state.setText(port?"ADB 127.0.0.1:5555 — TCP-порт открыт":"ADB 127.0.0.1:5555 — TCP-порт закрыт");
                result.setText((enable?"Включение":"Отключение")+" через Shizuku\n"+
                    "Код команды: "+command.code+"\n"+
                    (port?"TCP-подключение к порту 5555 установлено. Это не подтверждает ADB-авторизацию.":"На 5555 нет слушателя.")+
                    (command.output.isEmpty()?"":"\nОтвет: "+command.output));
            });
        }).start();
    }
    private void checkRoot(){
        result.setText("Проверка root...");
        new Thread(()->{
            CommandResult r=executeSu("id");
            boolean valid=r.code==0&&r.output.contains("uid=0");
            handler.post(()->{
                rootState.setText(valid?"Root — получен с разрешения системы":"Root — не предоставлен");
                result.setText(valid?"Root доступен для этого приложения после авторизации.\n"+r.output:
                    "Система не предоставила root приложению.\n"+r.output);
            });
        }).start();
    }
    private void settings(){
        try{startActivity(new Intent("android.settings.APPLICATION_DEVELOPMENT_SETTINGS"));}
        catch(Exception e){
            try{startActivity(new Intent(Settings.ACTION_SETTINGS));}
            catch(Exception ex){result.setText("Системные настройки недоступны.");}
        }
    }
}

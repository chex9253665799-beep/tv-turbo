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
    private final java.util.ArrayList<TextView> remoteButtons = new java.util.ArrayList<>();
    private ScrollView mainScroll;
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
        mainScroll=scroll;
        scroll.setDescendantFocusability(android.view.ViewGroup.FOCUS_AFTER_DESCENDANTS);
        scroll.setFillViewport(true);
        LinearLayout content=new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16),dp(12),dp(16),dp(16));
        content.setBackgroundColor(BACK);
        scroll.addView(content);
        TextView title=label("TURBO ROOT",25,WHITE,true);
        content.addView(title);
        TextView subtitle=label("Turbo Root Manager • v2.5 — этапы root-службы",14,SOFT,false);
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
        // Main TV remote screen: most useful controls visible without scrolling.
        LinearLayout out=panel();add(content,out,18);
        add(out,label("Результат",19,WHITE,true),0);
        result=label("Готово. Нажмите OK для проверки состояния.",16,SOFT,false);
        add(out,result,10);

        button(content,"★ Полная отладка запуска — ВСЕ ОШИБКИ",()->runFullLaunchDebug(),true);
        button(content,"★ Полная диагностика — одна кнопка",()->runFullSelfTest(),true);
        button(content,"Скопировать диагностический отчёт",()->copySelfTest(),false);
        button(content,"● Проверить службу и оба ADB-порта",()->checkAllStatus(),true);
        button(content,"ADB 7637: проверить авторизацию и UID",()->probeLocalAdb(),false);
        button(content,"▶ Запустить Turbo Root Service",()->startTurboService(),true);
        button(content,"＋ Включить ADB 5555",()->confirmTurboServicePort(true),true);
        button(content,"− Выключить ADB 5555",()->confirmTurboServicePort(false),false);

        LinearLayout advanced=new LinearLayout(this);
        advanced.setOrientation(LinearLayout.VERTICAL);
        advanced.setVisibility(View.GONE);
        button(content,"⚙ Дополнительные настройки",()->{
            boolean show=advanced.getVisibility()!=View.VISIBLE;
            advanced.setVisibility(show?View.VISIBLE:View.GONE);
            result.setText(show?"Открыты дополнительные настройки. Используйте стрелки вниз.":"Дополнительные настройки скрыты.");
            if(show){advanced.post(()->advanced.requestFocus());}
        },false);
        add(content,advanced,0);
        button(advanced,"Автозапуск после перезагрузки: ВКЛ / ВЫКЛ",()->toggleBoot(),false);
        button(advanced,"Диагностика службы и ADB (только чтение)",()->turboRootDiagnostics(),false);
        button(advanced,"Проверить сохранённый ADB 7637",()->checkSavedPort(),false);
        button(advanced,"Статус Shizuku",()->updateShizukuStatus(),false);
        button(advanced,"Открыть приложение Shizuku",()->openShizuku(),false);
        button(advanced,"Запросить разрешение Shizuku",()->requestShizuku(),false);
        button(advanced,"Проверить права Shizuku",()->checkShizukuUid(),false);
        button(advanced,"Включить ADB через Shizuku (резерв)",()->confirmPort(true),false);
        button(advanced,"Проверить порт 5555",()->checkPort(),false);
        button(advanced,"Проверить root и прошивку",()->probeIndependentRoot(),false);
        button(advanced,"Запустить собственный root-процесс (тест)",()->startOwnRootProbe(),false);
        button(advanced,"Остановить Turbo Root Service",()->stopTurboService(),false);
        button(advanced,"Информация о прошивке",()->diagnose(),false);
        button(advanced,"Открыть настройки разработчика",()->settings(),false);
        LinearLayout notes=panel();add(advanced,notes,16);
        add(notes,label("Важно",18,WHITE,true),0);
        add(notes,label("Не удаляйте Shizuku до проверки автозапуска после перезагрузки. Открытый ADB 5555 доступен другим устройствам в сети. Отключайте после использования.",14,SOFT,false),8);
        setContentView(scroll);
        for(int i=0;i<remoteButtons.size();i++){
            TextView current=remoteButtons.get(i);
            current.setNextFocusUpId(remoteButtons.get(Math.max(0,i-1)).getId());
            current.setNextFocusDownId(remoteButtons.get(Math.min(remoteButtons.size()-1,i+1)).getId());
        }
        if(!remoteButtons.isEmpty()){
            TextView first=remoteButtons.get(0);
            scroll.post(()->first.requestFocus());
        }
        checkAllStatus();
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
        TextView b=label(s,20,WHITE,true);
        b.setGravity(Gravity.CENTER);b.setMinHeight(dp(60));b.setPadding(dp(18),dp(17),dp(18),dp(17));
        b.setBackground(primary?accent():background(0xff2A3960,16));
        b.setOnClickListener(v->fn.run());
        b.setId(View.generateViewId());
        b.setFocusable(true);
        b.setFocusableInTouchMode(false);
        b.setOnFocusChangeListener((v,hasFocus)->{
            GradientDrawable drawable=primary?accent():background(0xff2A3960,16);
            if(hasFocus){
                drawable.setStroke(dp(3),0xff79E6FF);
                b.setScaleX(1.02f);
                b.setScaleY(1.02f);
            }else{
                b.setScaleX(1f);
                b.setScaleY(1f);
            }
            b.setBackground(drawable);
            if(hasFocus && mainScroll!=null) {
                mainScroll.post(()->mainScroll.requestChildRectangleOnScreen(
                    b,new android.graphics.Rect(0,0,b.getWidth(),b.getHeight()),false));
            }
        });
        b.setOnKeyListener((v,key,event)->{
            if(event.getAction()==android.view.KeyEvent.ACTION_UP &&
                (key==android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                 key==android.view.KeyEvent.KEYCODE_ENTER ||
                 key==android.view.KeyEvent.KEYCODE_NUMPAD_ENTER)){
                v.performClick();
                return true;
            }
            return false;
        });
        remoteButtons.add(b);
        add(c,b,14);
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
    private void openShizuku(){
        try{
            Intent intent=getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");
            if(intent==null){
                result.setText("Shizuku не найден. Для старой прошивки эта служба пока требуется отдельной установкой.");
                return;
            }
            startActivity(intent);
        }catch(Exception e){
            result.setText("Не получилось открыть Shizuku: "+e.getClass().getSimpleName());
        }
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

    private boolean canManagePort(){
        try {
            return Shizuku.pingBinder()
                && Shizuku.checkSelfPermission()==PackageManager.PERMISSION_GRANTED
                && Shizuku.getUid()==0;
        } catch(Throwable e){ return false; }
    }
    private void confirmPort(boolean enable){
        if(!canManagePort()){
            result.setText("Shizuku должен быть запущен, разрешён и иметь UID 0 (root).");
            return;
        }
        new AlertDialog.Builder(this)
          .setTitle(enable?"Включить сетевой ADB 5555?":"Отключить ADB 5555?")
          .setMessage(enable
              ?"ADB может стать доступен другим устройствам в вашей сети. Используйте только дома, в доверенной сети, и отключайте после проверки ТВ Турбо."
              :"Сетевой ADB будет отключён. Это может прервать активные ADB-подключения.")
          .setNegativeButton("Отмена",null)
          .setPositiveButton(enable?"Включить":"Отключить",(d,w)->managePort(enable))
          .show();
    }
    private CommandResult shizukuCommand(String script){
        Process process=null;
        try {
            java.lang.reflect.Method method=Shizuku.class.getDeclaredMethod(
                "newProcess",String[].class,String[].class,String.class);
            method.setAccessible(true);
            process=(Process)method.invoke(null,new String[]{"/system/bin/sh","-c",script},null,null);

            // The Shizuku remote Process implementation may not support
            // Process.waitFor(timeout, unit) consistently. Poll exitValue instead.
            Integer exitCode=null;
            long deadline=android.os.SystemClock.elapsedRealtime()+9000;
            while(android.os.SystemClock.elapsedRealtime()<deadline){
                try{
                    exitCode=process.exitValue();
                    break;
                }catch(IllegalArgumentException stillRunning){
                    Thread.sleep(200);
                }
            }
            if(exitCode==null){
                return new CommandResult(-2,
                    "Команда не сообщила о завершении за 9 секунд; состояние проверяется отдельно по TCP.");
            }

            StringBuilder out=new StringBuilder();
            try(BufferedReader reader=new BufferedReader(new InputStreamReader(process.getInputStream()))){
                String line;
                while((line=reader.readLine())!=null&&out.length()<1200)out.append(line).append('\n');
            }
            try(BufferedReader reader=new BufferedReader(new InputStreamReader(process.getErrorStream()))){
                String line;
                while((line=reader.readLine())!=null&&out.length()<1200)out.append(line).append('\n');
            }
            return new CommandResult(exitCode,out.toString().trim());
        }catch(Exception e){
            Throwable why=(e instanceof java.lang.reflect.InvocationTargetException)
                ?((java.lang.reflect.InvocationTargetException)e).getTargetException():e;
            return new CommandResult(-1,why.getClass().getSimpleName()+": "+why.getMessage());
        }finally {
            if(process!=null){
                try{ process.destroy(); }catch(Exception ignored){}
            }
        }
    }
    private void managePort(boolean enable){
        result.setText(enable?"Пытаемся включить ADB...":"Пытаемся отключить ADB...");
        new Thread(()->{
            if(!canManagePort()){
                handler.post(()->result.setText("Не удалось подтвердить root-права Shizuku."));
                return;
            }
            // No arbitrary command input. Make changes only after button confirmation.
            String script=enable
                ?"setprop service.adb.tcp.port 5555 && stop adbd && start adbd"
                :"setprop service.adb.tcp.port -1 && stop adbd && start adbd";
            CommandResult command=shizukuCommand(script);
            try{Thread.sleep(1100);}catch(InterruptedException ignored){}
            boolean open=portOpen(5555);
            handler.post(()->{
                state.setText(open?"ADB 127.0.0.1:5555 — TCP порт открыт":"ADB 127.0.0.1:5555 — порт закрыт");
                result.setText("Результат: "+(enable?"включение":"отключение")
                    +"\nКод команды: "+command.code
                    +"\nПорт 5555: "+(open?"открыт (TCP)":"закрыт")
                    +(command.output.isEmpty()?"":"\n"+command.output)
                    +"\nЭто проверка TCP-порта, а не полной ADB-авторизации.");
            });
        }).start();
    }
    private void startOwnRootProbe(){
        if(!canManagePort()){
            result.setText("Первый запуск нашего процесса требует уже разрешённого root: Shizuku UID 0. Без первичной авторизации обычный APK не может стать root.");
            return;
        }
        result.setText("Пробуем запустить отдельный процесс Turbo через Android app_process...");
        new Thread(()->{
            String apk=getApplicationInfo().sourceDir;
            String safeApk="'"+apk.replace("'","'\\''")+"'";
            String command="CLASSPATH="+safeApk+" /system/bin/app_process /system/bin ru.turbotv.adbunlock.RootProbe";
            CommandResult cr=shizukuCommand(command);
            boolean success=cr.code==0 && cr.output.contains("TURBO_ROOT_PROBE_V1")
                && cr.output.contains("root=true") && cr.output.contains("probe_complete");
            String info=(success
                ?"УСПЕХ: отдельный процесс нашего APK действительно запустился с UID 0."
                :"Собственный процесс пока не подтверждён.")
                +"\\nКод завершения: "+cr.code+"\\n"
                +(cr.output.isEmpty()?"Ответа нет":cr.output)
                +"\\n\\nЭто разовая проверка через существующий Shizuku. Автозапуск после перезагрузки пока не реализован.";
            handler.post(()->result.setText(info));
        }).start();
    }
    private void toggleBoot(){
        boolean enabled=getSharedPreferences("turbo_root",MODE_PRIVATE).getBoolean("auto_boot",false);
        new AlertDialog.Builder(this).setTitle(enabled?"Выключить автозапуск?":"Включить автозапуск Turbo Root?")
            .setMessage(enabled
                ?"Приложение перестанет пробовать автоматически запускать службу после перезагрузки."
                :"После перезагрузки приложение попробует использовать уже доступный и авторизованный локальный ADB 7637. Если shell имеет UID 0, будет запущена Turbo Root Service. Это не обходит авторизацию ADB. При успешном запуске приложение также включит сетевой порт 5555 для «ТВ Турбо». Включайте только в доверенной домашней сети: ADB может быть доступен другим устройствам. На вашей приставке работа после перезагрузки ещё не подтверждена.")
            .setNegativeButton("Отмена",null)
            .setPositiveButton(enabled?"Выключить":"Включить",(d,w)->{
                getSharedPreferences("turbo_root",MODE_PRIVATE).edit().putBoolean("auto_boot",!enabled).apply();
                result.setText("Автозапуск после загрузки: "+(!enabled?"ВКЛЮЧЁН":"ВЫКЛЮЧЕН")+
                    "\nДля проверки используется ADB 7637. Автозапуск root требует, чтобы ADB дал UID 0.");
            }).show();
    }
    private void runFullLaunchDebug(){
        new AlertDialog.Builder(this)
            .setTitle("Полный тест запуска Turbo Root")
            .setMessage("Проверит ADB 7637, root, доступность APK и RootProbe. Если разрешённый UID 0 подтверждён, попробует запустить собственную Turbo Root Service и собрать журнал ошибок. Прошивку и настройки ADB не меняет.")
            .setNegativeButton("Отмена",null)
            .setPositiveButton("Запустить тест",(d,w)->{
                result.setText("Идёт расширенная диагностика запуска и сбор ошибок...");
                new Thread(()->{
                    String report;
                    try{report=TurboLaunchDiagnostics.run(getApplicationContext());}
                    catch(Throwable error){report="Ошибка запуска диагностики: "+
                       error.getClass().getSimpleName()+": "+error.getMessage();}
                    final String finalReport=report;
                    handler.post(()->result.setText(finalReport));
                },"turbo-launch-diagnostics").start();
            }).show();
    }
    private void runFullSelfTest(){
        result.setText("Проверяем ADB, root, SELinux, прошивку и историю запуска. Настройки не меняем...");
        new Thread(()->{
            String report;
            try{report=TurboSelfTest.run(getApplicationContext());}
            catch(Throwable error){report="Ошибка самотеста: "+error.getClass().getSimpleName()+
                ": "+error.getMessage();}
            final String finalReport=report;
            handler.post(()->{
                result.setText(finalReport);
                mainScroll.post(()->mainScroll.requestChildRectangleOnScreen(
                    result,new android.graphics.Rect(0,0,result.getWidth(),Math.min(result.getHeight(),dp(260))),false));
            });
        },"turbo-self-test").start();
    }
    private void copySelfTest(){
        String report=getSharedPreferences("turbo_root",MODE_PRIVATE).getString("last_report","");
        if(report.isEmpty()){
            result.setText("Сначала нажмите «Полная диагностика — одна кнопка».");
            return;
        }
        android.content.ClipboardManager manager=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
        if(manager==null){result.setText("Буфер обмена недоступен.");return;}
        manager.setPrimaryClip(android.content.ClipData.newPlainText("Turbo Root Self-Test",report));
        result.setText("Отчёт скопирован. Можно вставить его сюда целиком для анализа.");
    }
    private void probeLocalAdb(){
        result.setText("ADB 7637: проверка протокола и UID (без изменений прошивки)...");
        new Thread(()->{
            String report;
            try(LocalAdbClient adb=new LocalAdbClient(7637)){
                String connection=adb.connect();
                if(!connection.startsWith("CONNECTED")){
                    report=connection;
                }else{
                    String uid=adb.shell("id -u");
                    report=connection+"\nADB shell UID: "+uid+
                        "\nЭто проверка. Команды управления приставкой не выполнялись.";
                }
            }catch(Exception error){report="ADB 7637: "+error.getClass().getSimpleName()+": "+error.getMessage();}
            final String message=report;
            handler.post(()->result.setText(message));
        }).start();
    }
    private String bootstrapViaLocalAdb(){
        // The device's already authorized local ADB must grant UID 0; no auth bypass.
        StringBuilder report=new StringBuilder("TURBO ROOT — проверка самостоятельного запуска\n");
        String connected;
        try(LocalAdbClient adb=new LocalAdbClient(7637)){
            connected=adb.connect();
        }catch(Exception e){connected="ERROR: "+e.getClass().getSimpleName()+": "+e.getMessage();}
        report.append("ADB 7637: ").append(connected).append('\n');
        if(!connected.startsWith("CONNECTED"))return report.toString();
        String uid=LocalAdbClient.shellOnce(7637,"id -u").trim();
        report.append("UID shell: ").append(uid).append('\n');
        if(!"0".equals(uid))return report.toString()+"Для запуска службы требуется авторизованный root (UID 0).";
        String apk=getApplicationInfo().sourceDir;
        String quoted="'"+apk.replace("'","'\\''")+"'";
        String readable=LocalAdbClient.shellOnce(7637,"test -r "+quoted+" && echo APK_READABLE || echo APK_UNREADABLE");
        report.append("Доступность APK: ").append(readable).append('\n');
        if(!"APK_READABLE".equals(readable.trim()))return report.toString()+"Запуск остановлен: APK недоступен.";
        String command="CLASSPATH="+quoted+
            " /system/bin/app_process /system/bin ru.turbotv.adbunlock.TurboRootService "+
            android.os.Process.myUid();
        // Collect stderr/stdout in a private diagnostic file, without changing firmware.
        String log="/data/local/tmp/turbo_root_start_v23.log";
        String run="(umask 077; "+command+" </dev/null >"+log+" 2>&1 & echo turbo_pid=$!)";
        String launched=LocalAdbClient.shellOnce(7637,run);
        report.append("Старт: ").append(launched).append('\n');
        String status="UNAVAILABLE";
        for(int i=0;i<7;i++){
            try{Thread.sleep(350);}catch(InterruptedException ignored){}
            status=TurboRootClient.call("STATUS");
            if(status.contains("protocol=4")&&status.contains("uid=0"))break;
        }
        report.append("Ответ службы: ").append(status).append('\n');
        if(status.contains("protocol=4")&&status.contains("uid=0")){
            return report.toString()+"УСПЕХ: Turbo Root запущена без Shizuku.";
        }
        String pid="";
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("turbo_pid=(\\d+)").matcher(launched);
        if(m.find())pid=m.group(1);
        if(!pid.isEmpty()){
            String alive=LocalAdbClient.shellOnce(7637,
                "kill -0 "+pid+" >/dev/null 2>&1 && echo PROCESS_ALIVE || echo PROCESS_EXITED");
            report.append("PID ").append(pid).append(": ").append(alive).append('\n');
        }
        String failure=LocalAdbClient.shellOnce(7637,
            "test -f "+log+" && (head -c 1200 "+log+") || echo NO_START_LOG");
        report.append("Журнал app_process:\n").append(failure).append('\n');
        report.append("Служба не запустилась; журнал покажет возможную причину.");
        return report.toString();
    }
    private void startTurboService(){
        result.setText("Проверяем собственную службу...");
        new Thread(()->{
            String old=TurboRootClient.call("STATUS");
            if(old.contains("protocol=4") && old.contains("uid=0")){
                handler.post(()->result.setText("Собственная Turbo Root Service уже работает.\\n"+old));
                return;
            }
            if(!canManagePort()){
                String resultAdb=bootstrapViaLocalAdb();
                handler.post(()->result.setText(resultAdb));
                return;
            }
            String apk=getApplicationInfo().sourceDir;
            String quoted="'"+apk.replace("'","'\\''")+"'";
            int clientUid=android.os.Process.myUid();
            // Android's app_process inherits UID 0 from the authorized bootstrap.
            // Redirect inherited descriptors so the bootstrap exits while our service keeps running.
            String cmd="(CLASSPATH="+quoted+
                 " /system/bin/app_process /system/bin ru.turbotv.adbunlock.TurboRootService "+
                 clientUid+" </dev/null >/dev/null 2>&1 &)";
            CommandResult started=shizukuCommand(cmd);
            String status="UNAVAILABLE";
            for(int i=0;i<10;i++){
                try{Thread.sleep(250);}catch(InterruptedException ignored){}
                status=TurboRootClient.call("STATUS");
                if(status.contains("protocol=4") && status.contains("uid=0"))break;
            }
            final String response="Служба: "+status+"\\nЗапуск: "+started.code+" "+started.output+
                 "\\nShizuku нужен только для первичного запуска этой версии.";
            handler.post(()->result.setText(response));
        }).start();
    }
    private void checkAllStatus(){
        result.setText("Проверяем службу и порты ADB 5555 / 7637...");
        new Thread(()->{
            String response=TurboRootClient.call("STATUS");
            boolean root=response.contains("protocol=4")&&response.contains("uid=0");
            boolean port5555=portOpen(5555);
            boolean port7637=portOpen(7637);
            handler.post(()->{
                rootState.setText(root?"Turbo Root — подключён, UID 0":"Turbo Root — служба недоступна");
                state.setText("TCP 5555: "+(port5555?"ОТКРЫТ":"ЗАКРЫТ")+
                    "  |  TCP 7637: "+(port7637?"ОТКРЫТ":"ЗАКРЫТ"));
                result.setText("Служба: "+response+
                    "\n5555: "+(port5555?"порт отвечает":"нет TCP-соединения")+
                    "\n7637: "+(port7637?"порт отвечает":"нет TCP-соединения")+
                    "\nДоступность TCP НЕ доказывает ADB-авторизацию или UID 0."+
                    "\nШтатные системные параметры не менялись.");
            });
        }).start();
    }
    private void checkSavedPort(){
        result.setText("Проверка 127.0.0.1:7637...");
        new Thread(()->{
            boolean open=portOpen(7637);
            handler.post(()->result.setText("ADB 7637: "+
                (open?"TCP-порт доступен. Требуется отдельно проверить авторизацию и UID shell.":
                      "TCP-порт закрыт либо соединение отклонено.")+
                "\nПроверка только читает состояние, ничего не переключает."));
        }).start();
    }
    private void turboRootDiagnostics(){
        result.setText("Получаем диагностику собственной службы...");
        new Thread(()->{
            String response=TurboRootClient.call("DIAG");
            handler.post(()->result.setText("Turbo Root Diagnostics:\n".replace("\n","\\n")+response));
        }).start();
    }
    private void turboServiceStatus(){
        result.setText("Проверяем Turbo Root Service...");
        new Thread(()->{
            String status=TurboRootClient.call("STATUS");
            boolean alive=status.contains("protocol=4") && status.contains("uid=0");
            boolean open=status.contains("port5555=OPEN");
            handler.post(()->{
                rootState.setText(alive?"Turbo Root Service — root подключён":"Turbo Root Service — требуется восстановление");
                state.setText(open?"ADB 5555 — открыт":alive?"ADB 5555 — закрыт":"ADB 5555 — не проверен");
                result.setText(alive?"Turbo Root Service: "+status:
                    "Связь со службой потеряна: "+status+
                    "\nВыберите «Запустить Turbo Root Service». Если служба остановилась, потребуется первоначальная авторизация root.");
            });
        }).start();
    }
    private void confirmTurboServicePort(boolean enable){
        new AlertDialog.Builder(this)
          .setTitle(enable?"Включить TCP ADB 5555?":"Отключить TCP ADB 5555?")
          .setMessage(enable
            ?"Порт 5555 может быть доступен устройствам вашей домашней сети. Используйте только в доверенной сети."
            :"Подключения к сетевому ADB могут прерваться.")
          .setNegativeButton("Отмена",null)
          .setPositiveButton(enable?"Включить":"Отключить",(d,w)->{
              result.setText("Выполняется команда через Turbo Root Service...");
              new Thread(()->{
                  String response=TurboRootClient.call(enable?"ENABLE":"DISABLE");
                  handler.post(()->result.setText("Turbo Root Service: "+response));
              }).start();
          }).show();
    }
    private void stopTurboService(){
        result.setText("Останавливаем собственную службу...");
        new Thread(()->{
            String response=TurboRootClient.call("STOP");
            handler.post(()->result.setText("Turbo Root Service: "+response));
        }).start();
    }
    private void probeIndependentRoot(){
        result.setText("Проверяем возможность запуска собственной службы без изменений прошивки...");
        new Thread(()->{
            CommandResult direct=executeSu("id");
            StringBuilder out=new StringBuilder();
            boolean directRoot=direct.code==0 && direct.output.contains("uid=0");
            out.append("Root напрямую из APK: ")
               .append(directRoot?"доступен":"нет доступа")
               .append("\n").append(direct.output).append("\n\n");
            if(canManagePort()){
                // Read-only diagnostics executed through the existing, user-authorized Shizuku service.
                CommandResult sys=shizukuCommand(
                    "id; getprop ro.secure; getprop ro.debuggable; getprop ro.adb.secure; getprop service.adb.tcp.port; " +
                    "command -v su || true; command -v magisk || true");
                out.append("Штатные параметры системы (без изменения):\n")
                   .append(sys.output.isEmpty()?"Нет ответа":sys.output)
                   .append("\nКод команды: ").append(sys.code);
            } else {
                out.append("Shizuku не подключён с root. Доступна только проверка напрямую.");
            }
            out.append("\n\nНаличие root внутри Shizuku не делает другие APK root-приложениями.");
            handler.post(()->result.setText(out.toString()));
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

package ru.turbotv.adbunlock;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Process;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** One-tap, strictly read-only troubleshooting report for Android TV 9. */
public final class TurboSelfTest {
    private TurboSelfTest(){}
    private static final String PREFS="turbo_root";
    private static boolean isListening(int port) {
        try(Socket s=new Socket()){
            s.connect(new InetSocketAddress("127.0.0.1",port),1100);
            return true;
        } catch(Exception ignored){return false;}
    }
    private static String tidy(String data){
        if(data==null)return "(no response)";
        String value=data.replace('\r',' ').replace('\n',' ').trim();
        return value.length()>200?value.substring(0,200)+"…":value;
    }
    private static void add(StringBuilder b,String title,String value){
        b.append(title).append(": ").append(tidy(value)).append('\n');
    }
    public static String run(Context context){
        StringBuilder b=new StringBuilder();
        b.append("TURBO ROOT — ОТЧЁТ ДИАГНОСТИКИ\n");
        b.append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.US).format(new Date())).append('\n');
        add(b,"Android API",String.valueOf(Build.VERSION.SDK_INT));
        add(b,"Аппаратная платформа",Build.HARDWARE);
        add(b,"UID приложения",String.valueOf(Process.myUid()));
        SharedPreferences p=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
        add(b,"Автозапуск включён",p.getBoolean("auto_boot",false)?"ДА":"НЕТ");
        add(b,"Получено событие загрузки",p.getString("boot_last_status","нет записи"));
        add(b,"Дата события загрузки",p.getString("boot_last_time","нет записи"));
        add(b,"Время работы с загрузки (сек)",String.valueOf(android.os.SystemClock.elapsedRealtime()/1000));
        try{
            boolean online=rikka.shizuku.Shizuku.pingBinder();
            add(b,"Shizuku доступен",online?"ДА":"НЕТ");
            if(online){
                boolean granted=rikka.shizuku.Shizuku.checkSelfPermission()==android.content.pm.PackageManager.PERMISSION_GRANTED;
                add(b,"Shizuku разрешение",granted?"ЕСТЬ":"НЕТ");
                if(granted)add(b,"Shizuku UID",String.valueOf(rikka.shizuku.Shizuku.getUid()));
            }
        }catch(Throwable e){add(b,"Shizuku статус","недоступно: "+e.getClass().getSimpleName());}
        boolean open5555=isListening(5555);
        add(b,"TCP 5555",open5555?"ОТКРЫТ":"ЗАКРЫТ");
        add(b,"TCP 7637",isListening(7637)?"ОТКРЫТ":"ЗАКРЫТ");
        String service=TurboRootClient.call("STATUS");
        add(b,"Наша служба",service);
        if(service.contains("protocol=4") && service.contains("uid=0")){
            add(b,"Root-сервер", "РАБОТАЕТ С UID 0");
            add(b,"SELinux и свойства",TurboRootClient.call("DIAG"));
        }else{
            add(b,"Root-сервер","НЕТ ДОСТУПНОЙ СЛУЖБЫ; это не означает отсутствия root у ADB");
        }
        if(open5555){
            try(LocalAdbClient adb5555=new LocalAdbClient(5555)){
                String handshake=adb5555.connect();
                add(b,"ADB 5555 handshake",handshake);
                if(handshake.startsWith("CONNECTED"))
                    add(b,"ADB 5555 shell UID",LocalAdbClient.shellOnce(5555,"id -u"));
            }catch(Exception ex){add(b,"ADB 5555 протокол",ex.getClass().getSimpleName()+": "+ex.getMessage());}
        }
        try(LocalAdbClient adb=new LocalAdbClient(7637)){
            String connection=adb.connect();
            add(b,"ADB 7637 handshake",connection);
            if(connection.startsWith("CONNECTED")){
                add(b,"ADB shell UID",LocalAdbClient.shellOnce(7637,"id -u"));
                add(b,"ADB shell SELinux",LocalAdbClient.shellOnce(7637,"id -Z"));
                add(b,"ro.secure",LocalAdbClient.shellOnce(7637,"getprop ro.secure"));
                add(b,"ro.debuggable",LocalAdbClient.shellOnce(7637,"getprop ro.debuggable"));
                add(b,"ro.adb.secure",LocalAdbClient.shellOnce(7637,"getprop ro.adb.secure"));
                add(b,"persist.adb.tcp.port",LocalAdbClient.shellOnce(7637,"getprop persist.adb.tcp.port"));
                add(b,"service.adb.tcp.port",LocalAdbClient.shellOnce(7637,"getprop service.adb.tcp.port"));
                add(b,"init.svc.adbd",LocalAdbClient.shellOnce(7637,"getprop init.svc.adbd"));
            }
        }catch(Exception ex){
            add(b,"ADB 7637 протокол",ex.getClass().getSimpleName()+": "+ex.getMessage());
        }
        b.append("ВАЖНО: проверки только читают состояние. Открытый TCP не доказывает ADB-авторизацию.\n");
        String report=b.toString();
        p.edit().putString("last_report",report).apply();
        return report;
    }
}

package ru.turbotv.adbunlock;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import java.net.InetSocketAddress;
import java.net.Socket;

public class BootReceiver extends BroadcastReceiver {
    private static final String CHANNEL="turbo_adb_boot";
    @Override public void onReceive(Context context, Intent intent) {
        if(!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        final PendingResult pending=goAsync();
        new Thread(()->{
            try{
                boolean port5555=isPortOpen(5555);
                boolean port7637=isPortOpen(7637);
                boolean enabled=context.getSharedPreferences("turbo_root",Context.MODE_PRIVATE).getBoolean("auto_boot",false);
                String message=enabled?tryAutoBoot(context):"Автозапуск службы выключен";
                String finalMessage=(message==null?"Root-служба и ADB 5555 восстановлены":message);
                context.getSharedPreferences("turbo_root",Context.MODE_PRIVATE).edit()
                    .putString("boot_last_time",new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss",java.util.Locale.US).format(new java.util.Date()))
                    .putString("boot_last_status","5555="+(port5555?"OPEN":"CLOSED")+
                      ", 7637="+(port7637?"OPEN":"CLOSED")+"; "+finalMessage)
                    .apply();
                if(enabled && message!=null)notifyUser(context,port7637,message);
                else if(!enabled && !port5555)notifyUser(context,port7637,message);
            }finally{pending.finish();}
        }).start();
    }
    private String tryAutoBoot(Context context){
        try(LocalAdbClient adb=new LocalAdbClient(7637)){
            String handshake=adb.connect();
            if(!handshake.startsWith("CONNECTED"))
                return "ADB 7637 недоступен для автозапуска: "+handshake;
            String uid=LocalAdbClient.shellOnce(7637,"id -u").trim();
            if(!"0".equals(uid))
                return "ADB shell UID="+uid+"; root-служба не запускалась.";
            String apk=context.getApplicationInfo().sourceDir;
            String quoted="'"+apk.replace("'","'\\''")+"'";
            String command="(CLASSPATH="+quoted+
              " /system/bin/app_process /system/bin ru.turbotv.adbunlock.TurboRootService "+
              android.os.Process.myUid()+" </dev/null >/dev/null 2>&1 &)";
            String commandResult=LocalAdbClient.shellOnce(7637,command);
            // The root service starts asynchronously; do not infer success from ADB command alone.
            Thread.sleep(450);
            String state=TurboRootClient.call("STATUS");
            if(state.contains("protocol=4") && state.contains("uid=0")){
                // Explicitly opted-in: make ADB 5555 available for the user's original TV Turbo.
                String enabled=TurboRootClient.call("ENABLE");
                if(enabled.contains("port5555=OPEN"))return null;
                return "Root-служба работает, но ADB 5555 не подтверждён: "+enabled;
            }
            return "ADB: "+commandResult+"; Автозапуск не подтверждён: "+state;
        }catch(Exception e){
            return "Автозапуск не выполнен: "+e.getClass().getSimpleName();
        }
    }
    private boolean isPortOpen(int port){
        try(Socket socket=new Socket()){
            socket.connect(new InetSocketAddress("127.0.0.1",port),700);
            return true;
        }catch(Exception ignored){return false;}
    }
    private void notifyUser(Context context,boolean port7637,String details){
        NotificationManager manager=(NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
        if(manager==null) return;
        if(Build.VERSION.SDK_INT>=26) {
            NotificationChannel channel=new NotificationChannel(CHANNEL,"Turbo ADB: состояние после запуска",
                    NotificationManager.IMPORTANCE_DEFAULT);
            channel.setDescription("Напоминание проверить ADB после перезагрузки ТВ-приставки");
            manager.createNotificationChannel(channel);
        }
        Intent open=new Intent(context,MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent click=PendingIntent.getActivity(context,0,open,
                PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=23?PendingIntent.FLAG_IMMUTABLE:0));
        Notification.Builder builder=Build.VERSION.SDK_INT>=26
                ?new Notification.Builder(context,CHANNEL):new Notification.Builder(context);
        builder.setSmallIcon(android.R.drawable.stat_notify_error)
                .setContentTitle("Turbo Root: проверьте ADB после запуска")
                .setContentText(details.length()>85?details.substring(0,85):details)
                .setContentIntent(click).setAutoCancel(true);
        manager.notify(5555,builder.build());
    }
}

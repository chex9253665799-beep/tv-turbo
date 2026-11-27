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
                boolean open=false;
                try(Socket socket=new Socket()) {
                    socket.connect(new InetSocketAddress("127.0.0.1",5555),700);
                    open=true;
                }catch(Exception ignored){}
                if(!open)notifyUser(context);
            }finally{pending.finish();}
        }).start();
    }
    private void notifyUser(Context context){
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
                .setContentTitle("Turbo ADB: порт 5555 закрыт")
                .setContentText("Откройте приложение и проверьте Shizuku перед подключением ТВ Турбо.")
                .setContentIntent(click).setAutoCancel(true);
        manager.notify(5555,builder.build());
    }
}

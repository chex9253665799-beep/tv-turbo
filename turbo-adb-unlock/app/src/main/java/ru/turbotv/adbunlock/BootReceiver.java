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
                if(!port5555)notifyUser(context,port7637);
            }finally{pending.finish();}
        }).start();
    }
    private boolean isPortOpen(int port){
        try(Socket socket=new Socket()){
            socket.connect(new InetSocketAddress("127.0.0.1",port),700);
            return true;
        }catch(Exception ignored){return false;}
    }
    private void notifyUser(Context context,boolean port7637){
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
                .setContentText(port7637?"Порт 7637 отвечает, но ADB 5555 закрыт. Проверьте службу.":"Порты 5555 и 7637 закрыты. Откройте Turbo Root.")
                .setContentIntent(click).setAutoCancel(true);
        manager.notify(5555,builder.build());
    }
}

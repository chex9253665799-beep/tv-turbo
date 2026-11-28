package ru.turbotv.adbunlock;

import android.content.Context;
import android.os.Process;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Explicit user-triggered diagnostics for an authorized, locally available ADB root.
 * May start TurboRootService. No system property or firmware changes are made.
 */
public final class TurboLaunchDiagnostics {
    private static final String LOG="/data/local/tmp/turbo_root_start_v26.log";
    private TurboLaunchDiagnostics(){}
    private static String shell(String command){
        return LocalAdbClient.shellOnce(7637,command);
    }
    private static String quote(String str){
        return "'"+str.replace("'","'\\''")+"'";
    }
    private static void field(StringBuilder sb,String name,String value){
        sb.append(name).append(": ").append(value==null?"":value.trim()).append('\n');
    }
    public static String run(Context context){
        StringBuilder report=new StringBuilder("TURBO ROOT — ПОЛНАЯ ОТЛАДКА ЗАПУСКА v2.6\n");
        report.append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.US).format(new Date())).append('\n');
        field(report,"UID приложения",String.valueOf(Process.myUid()));
        field(report,"Статус службы ДО запуска",TurboRootClient.call("STATUS"));
        String connection;
        try(LocalAdbClient adb=new LocalAdbClient(7637)){connection=adb.connect();}
        catch(Exception e){connection="ERROR "+e.getClass().getSimpleName()+": "+e.getMessage();}
        field(report,"ADB handshake",connection);
        if(!connection.startsWith("CONNECTED"))return save(context,report);
        String uid=shell("id -u").trim();
        field(report,"ADB UID",uid);
        field(report,"ADB SELinux",shell("id -Z"));
        if(!"0".equals(uid)){
            report.append("СТОП: root UID 0 не подтверждён. Запуск не выполнялся.\n");
            return save(context,report);
        }
        String apk=context.getApplicationInfo().sourceDir;
        String safeApk=quote(apk);
        field(report,"APK доступен root",shell("test -r "+safeApk+" && echo YES || echo NO"));
        String canRead=shell("test -r "+safeApk+" && echo YES || echo NO");
        if(!"YES".equals(canRead.trim())){
            report.append("СТОП: приложение недоступно для app_process.\n");
            return save(context,report);
        }
        // Check class loading and stderr independently before starting the long-running daemon.
        String cp="CLASSPATH="+safeApk+" /system/bin/app_process /system/bin ";
        String probe=shell(cp+"ru.turbotv.adbunlock.RootProbe 2>&1");
        field(report,"Тест RootProbe",probe);
        if(!probe.contains("probe_complete") || !probe.contains("root=true")){
            report.append("ОШИБКА: RootProbe не подтвердил выполнение нашего кода с UID 0.\n");
            return save(context,report);
        }
        // Synchronous foreground execution returns all socket bind / Java failures.
        String socketProbe=shell(cp+"ru.turbotv.adbunlock.TurboRootService "+Process.myUid()+" probe 2>&1");
        field(report,"Проверка сокета в переднем плане",socketProbe);
        if(!socketProbe.contains("SOCKET_PROBE_SUCCESS")){
            report.append("ИТОГ: ошибка создания серверного сокета или входа в Java. Фоновый запуск пропущен.\\n");
            return save(context,report);
        }
        field(report,"Поддержка setsid",shell("command -v setsid >/dev/null 2>&1 && echo YES || echo NO"));
        field(report,"Поддержка nohup",shell("command -v nohup >/dev/null 2>&1 && echo YES || echo NO"));
        String existing=TurboRootClient.call("STATUS");
        if(existing.contains("protocol=4")&&existing.contains("uid=0")){
            report.append("Служба уже работает: повторный запуск не требуется.\n");
            return save(context,report);
        }
        // Root-owned ephemeral log, file mode 0600 via umask 077; no persistent boot modifications.
        // Detach from ADB shell session when a standard utility exists.
        String setsid=shell("command -v setsid >/dev/null 2>&1 && echo YES || echo NO");
        String nohup=shell("command -v nohup >/dev/null 2>&1 && echo YES || echo NO");
        String detach="YES".equals(setsid.trim())?"setsid ":
                      "YES".equals(nohup.trim())?"nohup ":"";
        field(report,"Способ запуска",detach.isEmpty()?"обычный background (нет setsid/nohup)":detach.trim());
        String cmd="(umask 077; : >"+LOG+"; "+
            detach+cp+"ru.turbotv.adbunlock.TurboRootService "+Process.myUid()+
            " </dev/null >>"+LOG+" 2>&1 & echo turbo_pid=$!)";
        String launch=shell(cmd);
        field(report,"Команда запуска",launch);
        Matcher match=Pattern.compile("turbo_pid=(\\d+)").matcher(launch);
        String pid=match.find()?match.group(1):"";
        if(!pid.isEmpty())field(report,"PID сразу",shell("kill -0 "+pid+" >/dev/null 2>&1 && echo ALIVE || echo EXITED"));
        String status="";
        for(int i=0;i<7;i++){
            try{Thread.sleep(350);}catch(InterruptedException ignore){Thread.currentThread().interrupt();break;}
            status=TurboRootClient.call("STATUS");
            if(status.contains("protocol=4")&&status.contains("uid=0"))break;
        }
        field(report,"Состояние службы ПОСЛЕ запуска",status);
        if(!pid.isEmpty()){
            field(report,"PID после попытки связи",shell("kill -0 "+pid+" >/dev/null 2>&1 && echo ALIVE_OR_ZOMBIE || echo EXITED"));
            field(report,"Состояние процесса",shell("test -r /proc/"+pid+"/status && grep -E '^(Name|State|PPid|Uid):' /proc/"+pid+"/status || echo PROC_GONE"));
        }
        String log=shell("test -r "+LOG+" && tail -c 1700 "+LOG+" || echo LOG_NOT_CREATED");
        field(report,"stdout/stderr сервера",log);
        field(report,"Есть файл журнала",shell("test -f "+LOG+" && ls -l "+LOG+" || echo NO_LOG_FILE"));
        if(!status.contains("protocol=4") || !status.contains("uid=0")){
            // A small targeted snapshot; do not dump device logs or personal app content.
            field(report,"Процессы TurboRoot",
                shell("ps -A | grep -F ru.turbotv.adbunlock.TurboRootService | head -n 3"));
            field(report,"Последние ошибки запуска",
                shell("logcat -d -t 160 -v brief 2>/dev/null | grep -E 'TURBO_STAGE|TurboRootService|AndroidRuntime|FATAL EXCEPTION|avc: denied' | tail -n 8"));
            report.append("ИТОГ: служба не подтвердила запуск. Причину ищите выше в stdout/stderr.\n");
        }else{
            report.append("ИТОГ: root-служба запущена без Shizuku.\n");
        }
        return save(context,report);
    }
    private static String save(Context context,StringBuilder report){
        String value=report.toString();
        context.getSharedPreferences("turbo_root",Context.MODE_PRIVATE)
            .edit().putString("last_report",value).apply();
        return value;
    }
}

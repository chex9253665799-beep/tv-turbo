package ru.turbotv.adbunlock;

import android.net.Credentials;
import android.net.LocalServerSocket;
import android.net.LocalSocket;
import android.os.Process;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.BufferedWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.TimeUnit;

/**
 * Privileged process launched by Android app_process, not an Android Service.
 * Does not grant root. Requires an already authorized privileged bootstrap.
 * Accepts only connections from the app UID passed at startup.
 */
public final class TurboRootService {
    static final String SOCKET_NAME="turbotv_root_manager_v4";
    static final int PROTOCOL_VERSION=4;
    private TurboRootService(){}
    private static void stage(String name){
        String message="TURBO_STAGE "+name+" uid="+Process.myUid()+" pid="+Process.myPid();
        System.err.println(message);
        try{android.util.Log.i("TurboRootService",message);}catch(Throwable ignored){}
    }

    private static boolean portOpen(){
        try(Socket s=new Socket()){
            s.connect(new InetSocketAddress("127.0.0.1",5555),850);
            return true;
        }catch(Exception e){return false;}
    }
    private static String exec(String script){
        java.lang.Process p=null;
        try{
            p=new ProcessBuilder("/system/bin/sh","-c",script).redirectErrorStream(true).start();
            if(!p.waitFor(8,TimeUnit.SECONDS)){
                p.destroy();
                return "timeout";
            }
            StringBuilder result=new StringBuilder();
            try(BufferedReader r=new BufferedReader(new InputStreamReader(p.getInputStream()))){
                String line;
                while((line=r.readLine())!=null && result.length()<500)
                    result.append(line).append(" ");
            }
            return "exit="+p.exitValue()+" "+result.toString().trim();
        }catch(Exception e){return "error="+e.getClass().getSimpleName();}
        finally{if(p!=null)p.destroy();}
    }
    private static String handle(String command){
        if("STATUS".equals(command)){
            return "protocol="+PROTOCOL_VERSION+" uid="+Process.myUid()+" pid="+Process.myPid()
                +" port5555="+(portOpen()?"OPEN":"CLOSED");
        }
        if("DIAG".equals(command)){
            // Read-only diagnostics; never expose arbitrary command execution to clients.
            return "protocol="+PROTOCOL_VERSION+" uid="+Process.myUid()+
                   " pid="+Process.myPid()+" selinux="+exec("id -Z")+
                   " ro.secure="+exec("getprop ro.secure")+
                   " ro.debuggable="+exec("getprop ro.debuggable")+
                   " ro.adb.secure="+exec("getprop ro.adb.secure")+
                   " tcp.port="+exec("getprop service.adb.tcp.port")+
                   " persist.tcp.port="+exec("getprop persist.adb.tcp.port");
        }
        if("ENABLE".equals(command)){
            String r=exec("setprop service.adb.tcp.port 5555 && stop adbd && start adbd");
            return r+" port5555="+(portOpen()?"OPEN":"CLOSED");
        }
        if("DISABLE".equals(command)){
            String r=exec("setprop service.adb.tcp.port -1 && stop adbd && start adbd");
            return r+" port5555="+(portOpen()?"OPEN":"CLOSED");
        }
        if("STOP".equals(command)){return "STOPPED";}
        return "UNKNOWN_COMMAND";
    }
    public static void main(String[] args){
        stage("MAIN_ENTER");
        if(Process.myUid()!=0){stage("REJECT_NOT_ROOT");return;}
        if(args.length<1 || args.length>2){stage("REJECT_ARGUMENTS");return;}
        int allowedUid;
        try{allowedUid=Integer.parseInt(args[0]);}catch(NumberFormatException e){return;}
        if(allowedUid<10000 || allowedUid==Process.myUid()){stage("REJECT_ALLOWED_UID");return;}
        stage("UID_OK_ALLOWED_"+allowedUid);
        stage("SOCKET_BIND_START");
        try(LocalServerSocket server=new LocalServerSocket(SOCKET_NAME)){
            stage("SOCKET_READY");
            if(args.length==2 && "probe".equals(args[1])){
                stage("SOCKET_PROBE_SUCCESS");
                return;
            }
            while(true){
                try(LocalSocket connection=server.accept()){
                    Credentials credentials=connection.getPeerCredentials();
                    if(credentials==null)continue;
                    if(credentials.getUid()!=allowedUid){
                        try{
                            BufferedWriter denied=new BufferedWriter(new OutputStreamWriter(connection.getOutputStream()));
                            denied.write("DENIED_UID");denied.newLine();denied.flush();
                        }catch(Exception ignored){}
                        continue;
                    }
                    connection.setSoTimeout(6000);
                    try(BufferedReader in=new BufferedReader(new InputStreamReader(connection.getInputStream()));
                        BufferedWriter out=new BufferedWriter(new OutputStreamWriter(connection.getOutputStream()))){
                        String line=in.readLine();
                        String answer=handle(line);
                        out.write(answer);out.newLine();out.flush();
                        if("STOP".equals(line))break;
                    }
                }catch(Exception ignored){}
            }
        }catch(Throwable e){
            stage("SERVER_FAILURE_"+e.getClass().getSimpleName());
            e.printStackTrace(System.err);
        }finally{stage("MAIN_EXIT");}
    }
}

package ru.turbotv.adbunlock;

import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;

/** Fixed, allowlisted local commands. Never accepts arbitrary shell input. */
public final class TurboRootClient {
    private TurboRootClient(){}
    public static String call(String command){
        if(!("STATUS".equals(command)||"ENABLE".equals(command)||
             "DISABLE".equals(command)||"STOP".equals(command)||"DIAG".equals(command))) return "INVALID_COMMAND";
        try(LocalSocket socket=new LocalSocket()){
            socket.connect(new LocalSocketAddress(TurboRootService.SOCKET_NAME,
                LocalSocketAddress.Namespace.ABSTRACT));
            socket.setSoTimeout(7000);
            android.net.Credentials peer=socket.getPeerCredentials();
            if(peer==null) return "UNAVAILABLE: нельзя проверить сервер";
            if(peer.getUid()!=0) return "REJECTED: сервер не root (uid="+peer.getUid()+")";
            BufferedWriter out=new BufferedWriter(new OutputStreamWriter(socket.getOutputStream()));
            BufferedReader in=new BufferedReader(new InputStreamReader(socket.getInputStream()));
            out.write(command);
            out.newLine();
            out.flush();
            String reply=in.readLine();
            if(reply==null)return "DISCONNECTED: сервер закрыл соединение; appUid="+android.os.Process.myUid();
            if("DENIED_UID".equals(reply))return "DENIED_UID: сервер не разрешил UID клиента "+android.os.Process.myUid()+"; нужен новый экземпляр службы.";
            return reply;
        }catch(java.io.IOException e){
            String message=e.getMessage()==null?"":e.getMessage();
            if(message.toLowerCase(java.util.Locale.ROOT).contains("broken pipe"))
                return "DISCONNECTED: Broken pipe; appUid="+android.os.Process.myUid()+"; сервер закрыл соединение до ответа.";
            return "UNAVAILABLE: "+e.getClass().getSimpleName()+": "+message;
        }catch(Exception e){return "UNAVAILABLE: "+e.getClass().getSimpleName();}
    }
}

package ru.turbotv.adbunlock;

import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;

/** Commands are fixed strings; no general-purpose shell access. */
public final class TurboRootClient {
    private TurboRootClient(){}
    public static String call(String command){
        if(!("STATUS".equals(command)||"ENABLE".equals(command)||
             "DISABLE".equals(command)||"STOP".equals(command)))return "INVALID_COMMAND";
        try(LocalSocket socket=new LocalSocket()){
            socket.connect(new LocalSocketAddress(TurboRootService.SOCKET_NAME,
                 LocalSocketAddress.Namespace.ABSTRACT));
            socket.setSoTimeout(10000);
            BufferedWriter output=new BufferedWriter(new OutputStreamWriter(socket.getOutputStream()));
            BufferedReader input=new BufferedReader(new InputStreamReader(socket.getInputStream()));
            output.write(command);output.newLine();output.flush();
            String response=input.readLine();
            return response==null?"NO_RESPONSE":response;
        }catch(Exception e){return "UNAVAILABLE: "+e.getClass().getSimpleName()+": "+e.getMessage();}
    }
}

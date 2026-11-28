package ru.turbotv.adbunlock;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * Minimal local-only legacy Android 9 ADB client. No authentication bypass:
 * only executes a restricted shell command after adbd explicitly accepts CNXN.
 */
public final class LocalAdbClient implements AutoCloseable {
    private static final int CNXN=0x4e584e43, AUTH=0x48545541, OPEN=0x4e45504f;
    private static final int OKAY=0x59414b4f, WRTE=0x45545257, CLSE=0x45534c43;
    private static final int STLS=0x534c5453;
    private final Socket socket;
    private final DataInputStream in;
    private final DataOutputStream out;
    private int remoteId=0;
    private int maxData=4096;
    private boolean ready=false;

    private static final class Packet {
        int cmd,arg0,arg1;
        byte[] payload;
        Packet(int cmd,int arg0,int arg1,byte[] payload){
            this.cmd=cmd;this.arg0=arg0;this.arg1=arg1;this.payload=payload;
        }
    }
    public LocalAdbClient(int port) throws IOException {
        if(port!=7637 && port!=5555)throw new IOException("Only local known ADB ports permitted");
        socket=new Socket();
        socket.connect(new InetSocketAddress("127.0.0.1",port),1500);
        socket.setSoTimeout(4500);
        in=new DataInputStream(socket.getInputStream());
        out=new DataOutputStream(socket.getOutputStream());
    }
    private static int readInt(DataInputStream s) throws IOException {
        return Integer.reverseBytes(s.readInt());
    }
    private static void writeInt(DataOutputStream s,int value) throws IOException {
        s.writeInt(Integer.reverseBytes(value));
    }
    private Packet read() throws IOException {
        int cmd=readInt(in),a=readInt(in),b=readInt(in),len=readInt(in);
        int checksum=readInt(in),magic=readInt(in);
        if(magic!=(cmd^0xffffffff))throw new IOException("Invalid ADB magic");
        if(len<0 || len>65536)throw new IOException("ADB payload too large");
        byte[] payload=new byte[len];
        in.readFully(payload);
        int sum=0;
        for(byte v:payload)sum+=(v&0xff);
        if(sum!=checksum)throw new IOException("ADB checksum mismatch");
        return new Packet(cmd,a,b,payload);
    }
    private void write(int command,int a,int b,byte[] data) throws IOException {
        if(data==null)data=new byte[0];
        int sum=0;
        for(byte v:data)sum+=(v&0xff);
        writeInt(out,command);writeInt(out,a);writeInt(out,b);
        writeInt(out,data.length);writeInt(out,sum);
        writeInt(out,command^0xffffffff);
        out.write(data);out.flush();
    }
    private static byte[] str(String value){
        return (value+"\0").getBytes(StandardCharsets.UTF_8);
    }
    public String connect(){
        try{
            write(CNXN,0x01000000,4096,str("host::turbo-root"));
            Packet p=read();
            if(p.cmd==AUTH)return "AUTH_REQUIRED: ADB требует авторизацию, доступ не предоставлен";
            if(p.cmd==STLS)return "TLS_REQUIRED: устаревший клиент не выполняет TLS-сопряжение";
            if(p.cmd!=CNXN)return "NOT_ADB: неожиданный ответ "+Integer.toHexString(p.cmd);
            ready=true;
            maxData=Math.min(4096,Math.max(256,p.arg1));
            return "CONNECTED: ADB handshake принят";
        }catch(Exception e){return "ERROR: "+e.getClass().getSimpleName()+": "+e.getMessage();}
    }
    /** A fresh ADB connection for every shell call avoids mixing trailing frames
     * from different ADB streams, which caused shifted diagnostic fields. */
    public static String shellOnce(int port,String command){
        try(LocalAdbClient client=new LocalAdbClient(port)){
            String connected=client.connect();
            if(!connected.startsWith("CONNECTED"))return connected;
            return client.shell(command);
        }catch(Exception error){
            return "ADB_IO_ERROR: "+error.getClass().getSimpleName()+": "+error.getMessage();
        }
    }
    public String shell(String command){
        if(!ready)return "NOT_CONNECTED";
        if(command==null || command.length()>480 || command.indexOf('\n')>=0 || command.indexOf('\r')>=0)
            return "INVALID_COMMAND";
        try{
            byte[] data=str("shell:"+command);
            if(data.length>maxData)return "COMMAND_TOO_LONG";
            write(OPEN,1,0,data);
            ByteArrayOutputStream result=new ByteArrayOutputStream();
            for(int n=0;n<80;n++){
                Packet p=read();
                if(p.cmd==OKAY){remoteId=p.arg0;continue;}
                if(p.cmd==WRTE){
                    remoteId=p.arg0;
                    if(result.size()+p.payload.length>2048)return "OUTPUT_TOO_LONG";
                    result.write(p.payload);
                    write(OKAY,1,remoteId,null);
                    continue;
                }
                if(p.cmd==CLSE){
                    write(CLSE,1,p.arg0,null);
                    return result.toString("UTF-8").trim();
                }
                return "UNEXPECTED: "+Integer.toHexString(p.cmd);
            }
            return "LIMIT_REACHED";
        }catch(Exception e){return "SHELL_ERROR: "+e.getClass().getSimpleName()+": "+e.getMessage();}
    }
    public void close(){
        try{socket.close();}catch(IOException ignored){}
    }
}

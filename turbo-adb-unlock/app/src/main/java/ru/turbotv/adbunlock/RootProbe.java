package ru.turbotv.adbunlock;

import java.io.BufferedReader;
import java.io.FileReader;

/**
 * Minimal isolated process probe. The launching process determines its UID.
 * Does not grant privileges and does not expose a privileged command interface.
 */
public final class RootProbe {
    private RootProbe() {}

    public static void main(String[] args) {
        int uid=android.os.Process.myUid();
        int pid=android.os.Process.myPid();
        System.out.println("TURBO_ROOT_PROBE_V1");
        System.out.println("uid="+uid);
        System.out.println("pid="+pid);
        System.out.println("root="+(uid==0));
        String context="not_available";
        try(BufferedReader reader=new BufferedReader(new FileReader("/proc/self/attr/current"))){
            context=reader.readLine();
        }catch(Exception ignored){}
        System.out.println("selinux="+context);
        System.out.println("probe_complete");
    }
}

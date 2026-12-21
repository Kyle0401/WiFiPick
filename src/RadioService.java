package cn.local.wifipick;
import android.os.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** One Shizuku UserService for the current interactive session. No shell interpreter or user-supplied commands. */
public final class RadioService extends Binder {
    static final String TOKEN="cn.local.wifipick.RadioService";
    static final int CHECK=1, PICK=2, AUTO=3, INSPECT=4, BAND=5;
    public RadioService(){attachInterface(null,TOKEN);}
    @Override protected boolean onTransact(int code,Parcel data,Parcel reply,int flags)throws RemoteException{
        if(code==16777115){System.exit(0);return true;}
        if(code<CHECK || code>BAND)return super.onTransact(code,data,reply,flags);
        data.enforceInterface(TOKEN);
        String ssid=data.readString(), bssid=data.readString();
        String result;
        try{result=run(code,ssid,bssid);}
        catch(Exception e){result="error||";}
        reply.writeNoException();reply.writeString(result);return true;
    }
    private static String run(int op,String ssid,String mac)throws Exception{
        if(android.os.Process.myUid()!=2000)return "uid||";
        if(op==INSPECT)return Hotspot.perform(false,0,0);
        if(op==BAND){
            if(ssid==null||mac==null||!ssid.matches("[123]")||!mac.matches("[123]"))return "bad";
            return Hotspot.perform(true,Integer.parseInt(ssid),Integer.parseInt(mac));
        }
        if(op!=CHECK && (!Report.supportedName(ssid) || !Radio.validMac(mac)))return "bad||";
        String state="read";
        if(op!=CHECK){
            String help=execute(null,"/system/bin/cmd","wifi","help");
            if(!Report.canTarget(help))return "unsupported||";
            String cmd=op==AUTO?execute(null,"/system/bin/cmd","wifi","connect-network",ssid,"open"):
                execute(null,"/system/bin/cmd","wifi","connect-network",ssid,"open","-b",mac);
            String result=cmd.toLowerCase(Locale.ROOT);
            if(result.contains("exception") || result.contains("denied") || result.contains("not allowed")
              || result.contains("not have access") || result.contains("failure") || result.contains("failed")
              || result.contains("invalid") || result.contains("unknown") || result.contains("error"))return "denied||";
            state=op==AUTO?"auto":"set";
            Thread.sleep(900);
        }
        Report report=new Report(ssid);
        try{execute(report,"/system/bin/dumpsys","-t","5","wifi");}
        catch(Exception e){return state+"|unknown|";}
        return state+"|"+report.saved()+"|"+report.bands();
    }
    private static String execute(Report receiver,String... args)throws Exception{
        java.lang.Process proc=new ProcessBuilder(args).redirectErrorStream(true).start();
        ScheduledExecutorService deadline=Executors.newSingleThreadScheduledExecutor();
        deadline.schedule(()->proc.destroyForcibly(),8,TimeUnit.SECONDS);
        try(BufferedReader r=new BufferedReader(new InputStreamReader(proc.getInputStream(),"UTF-8"))){
            String line;StringBuilder out=new StringBuilder();
            while((line=r.readLine())!=null){
                if(receiver!=null)receiver.line(line);
                else if(out.length()<64000)out.append(line).append('\n');
            }
            if(!proc.waitFor(1,TimeUnit.SECONDS))throw new IOException("wifi service timeout");
            // Android's help handler can exit with 255 even on a complete usage listing.
            boolean listing=args.length==3 && "help".equals(args[2]) && Report.canTarget(out.toString());
            if(proc.exitValue()!=0 && !listing)throw new IOException("wifi service failed");
            return out.toString();
        }finally{deadline.shutdownNow();proc.destroy();}
    }
}

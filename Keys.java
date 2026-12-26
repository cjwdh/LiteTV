package cn.living.light;

import android.net.LocalServerSocket;
import android.net.LocalSocket;
import java.io.File;
import android.app.Instrumentation;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import java.util.Timer;
import java.util.TimerTask;

/** Only the paired TV app can request a fixed remote key. No network listener. */
public final class Keys {
 private static final Instrumentation device=new Instrumentation();
 private static int held,count;
 private static final Timer timer=new Timer(true);
 private static TimerTask repeatTask;
 private static long begin,until,next;
 private static void event(int code,int action,long down,int repeat){
  device.sendKeySync(new KeyEvent(down,SystemClock.uptimeMillis(),action,code,repeat,0,-1,0,
   repeat==1?KeyEvent.FLAG_LONG_PRESS:0,0x101));
 }
 private static synchronized void release(){
  if(repeatTask!=null){repeatTask.cancel();repeatTask=null;}
  int old=held;held=0;
  if(old!=0)event(old,1,begin,0);
 }
 private static synchronized void tick(){
  if(held==0)return;
  long now=SystemClock.uptimeMillis();
  if(now>=until||now-begin>20000){release();return;}
  if(now>=next){next=now+140;event(held,0,begin,++count);}
 }
 private static synchronized boolean key(int code){
  if(code==204)return true;
  if(code==202){release();return true;}
  if(code==203){if(held!=0)until=SystemClock.uptimeMillis()+850;return held!=0;}
  release();
  long now=SystemClock.uptimeMillis();
  if(code>=100&&code<=136){
   int n=code-100;
   int x=n==36?197:130+80*(n%6), y=n==36?301:394+80*(n/6);
   for(int a=0;a<=1;a++){
    MotionEvent ev=MotionEvent.obtain(now,SystemClock.uptimeMillis(),a,x,y,0);
    ev.setSource(0x1002);
    try{device.sendPointerSync(ev);}finally{ev.recycle();}
   }
   SystemClock.sleep(75);
   long t=SystemClock.uptimeMillis();
   event(23,0,t,0);event(23,1,t,0);SystemClock.sleep(75);
   return true;
  }
  if(code==200||code==201){
   held=code==200?21:22;begin=now;count=0;next=now+380;until=now+850;
   event(held,0,begin,0);
   repeatTask=new TimerTask(){
    public void run(){
     synchronized(Keys.class){
      if(this!=repeatTask){cancel();return;}
      try{tick();}catch(Exception e){try{release();}catch(Exception ignored){}}
     }
    }
   };
   timer.schedule(repeatTask,380,40);
   return true;
  }
  if(code!=4&&(code<19||code>25)&&code!=82&&code!=166&&code!=167)return false;
  event(code,0,now,0);event(code,1,now,0);return true;
 }
 public static void main(String[] args) throws Exception {
  if(android.os.Process.myUid()!=2000||args.length!=2)return;
  int uid=Integer.parseInt(args[0]);
  File apk=new File(args[1]);
  if(uid<10000||!apk.isFile())return;
  android.os.Looper.prepareMainLooper();
  LocalServerSocket listener=new LocalServerSocket("cn.living.light.keys13");

  final java.util.concurrent.ExecutorService dispatch=java.util.concurrent.Executors.newSingleThreadExecutor();
  try{
   while(apk.isFile()){
    LocalSocket client=listener.accept();
    try{
     if(!apk.isFile()||client.getPeerCredentials().getUid()!=uid)continue;
     client.setSoTimeout(1500);
     final int k=client.getInputStream().read();
     boolean ok=dispatch.submit(new java.util.concurrent.Callable<Boolean>(){public Boolean call(){return key(k);}}).get();
     client.getOutputStream().write(ok?1:0);
    }catch(Exception e){e.printStackTrace();}finally{client.close();}
   }
  }finally{timer.cancel();dispatch.shutdownNow();release();listener.close();}
 }
}

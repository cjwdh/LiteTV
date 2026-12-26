package cn.living.light;

import android.os.SystemClock;
import java.io.IOException;
import java.net.*;
import java.util.UUID;
import java.util.concurrent.*;

/** UTC anchored to elapsed time. The TV's automatic wall clock can be hours off. */
final class BeijingTime {
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private volatile long anchor, nextAttempt;
 private long preferNetworkUntil;
 private static final long HALF_HOUR=1800000L;

 long now(){
  long offset=anchor;
  return offset==0?0:offset+SystemClock.elapsedRealtime();
 }
 void close(){worker.shutdownNow();}
 boolean nextRetry(){return nextAttempt!=0&&nextAttempt!=Long.MAX_VALUE;}
 private static boolean plausible(long utc){return utc>=1704067200000L && utc<4102444800000L;}
 synchronized void fromPhone(long utc){
  long elapsed=SystemClock.elapsedRealtime();
  if(elapsed>=preferNetworkUntil && plausible(utc))anchor=utc-elapsed;
 }
 private synchronized void fromServer(long utc,long received){
  anchor=utc-received;
  preferNetworkUntil=received+2*HALF_HOUR;
  nextAttempt=received+HALF_HOUR;
 }
 // Called on the main thread only while HOME is visible. No per-tick I/O.
 void refresh(){
  if(SystemClock.elapsedRealtime()<nextAttempt||worker.isShutdown())return;
  nextAttempt=Long.MAX_VALUE;
  worker.execute(new Runnable(){public void run(){
   try{
    for(String host:new String[]{"ntp.tencent.com","ntp1.aliyun.com"}){
     if(Thread.currentThread().isInterrupted())return;
     try{query(host);return;}catch(Exception ignored){}
    }
   }finally{
    if(nextAttempt==Long.MAX_VALUE)nextAttempt=SystemClock.elapsedRealtime()+(anchor==0?60000:600000);
   }
  }});
 }
 private void query(String host)throws IOException{
  InetAddress address=InetAddress.getByName(host);
  DatagramSocket socket=new DatagramSocket();
  try{
   socket.connect(address,123);
   socket.setSoTimeout(1800);
   byte[] data=new byte[48];
   data[0]=0x23;
   // An NTP server echoes the client transmit field as its originate field.
   // Use a nonce so that validation is independent of the TV clock.
   long nonce=UUID.randomUUID().getLeastSignificantBits();
   for(int i=0;i<8;i++)data[40+i]=(byte)(nonce>>>(56-8*i));
   long start=SystemClock.elapsedRealtime();
   socket.send(new DatagramPacket(data,data.length,address,123));
   DatagramPacket reply=new DatagramPacket(new byte[512],512);
   socket.receive(reply);
   long end=SystemClock.elapsedRealtime();
   fromServer(decode(reply.getData(),reply.getLength(),nonce,end-start),end);
  }finally{socket.close();}
 }
 static long decode(byte[] data,int length,long nonce,long elapsed)throws IOException{
  if(length<48||elapsed<0||elapsed>2000||(data[0]&7)!=4||(data[0]&192)==192||
     (data[0]&56)<24||(data[0]&56)>32||data[1]<1||data[1]>15)throw new IOException();
  for(int i=0;i<8;i++)if(data[24+i]!=(byte)(nonce>>>(56-8*i)))throw new IOException();
  long seconds=0,fraction=0;
  for(int i=0;i<4;i++){
   seconds=seconds*256+(data[40+i]&255);
   fraction=fraction*256+(data[44+i]&255);
  }
  if(seconds==0&&fraction==0)throw new IOException();
  if(seconds<2208988800L)seconds+=4294967296L; // NTP era rollover in 2036
  long utc=(seconds-2208988800L)*1000+((fraction*1000)>>>32)+elapsed/2;
  if(!plausible(utc))throw new IOException();
  return utc;
 }
}

package cn.living.light;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.*;

/** JVM-only checks for the time reply parser. Does not use the network. */
public final class ClockCheck {
 private static final long nonce=0x8bc9b03358ff1234L;
 private static byte[] reply(long utc){
  ByteBuffer buf=ByteBuffer.allocate(48);
  buf.put((byte)0x24).put((byte)2);
  buf.position(24);buf.putLong(nonce);
  buf.position(40);buf.putInt((int)(utc/1000+2208988800L)).putInt(0x80000000);
  return buf.array();
 }
 private static void reject(byte[] data,int size,long echoed,long latency)throws Exception{
  try{BeijingTime.decode(data,size,echoed,latency);throw new AssertionError("invalid sample accepted");}
  catch(IOException expected){}
 }
 public static void main(String[] args)throws Exception{
  SimpleDateFormat fmt=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS",Locale.US);
  fmt.setTimeZone(TimeZone.getTimeZone("Asia/Shanghai"));
  for(String date:new String[]{"2026-12-27 00:00:00.000","2040-01-01 00:00:00.000"}){
   long utc=fmt.parse(date).getTime();
   byte[] data=reply(utc);
   long result=BeijingTime.decode(data,48,nonce,100);
   if(result!=utc+550)throw new AssertionError("wrong timestamp");
   System.out.println("Beijing "+fmt.format(new Date(result)));
   reject(data,47,nonce,0);reject(data,48,0,0);reject(data,48,nonce,2100);
   data[0]=(byte)0xe4;reject(data,48,nonce,0);
   data[0]=0x23;reject(data,48,nonce,0);
   data[0]=0x24;data[1]=0;reject(data,48,nonce,0);
   data[1]=16;reject(data,48,nonce,0);
  }
  System.out.println("NTP checks OK");
 }
}

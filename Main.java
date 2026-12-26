package cn.living.light;
import android.app.*;
import android.view.inputmethod.*;
import android.content.*;
import android.content.pm.ResolveInfo;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.AudioManager;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.*;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.BarcodeFormat;

public class Main extends Activity {
 final java.util.concurrent.ThreadPoolExecutor web=new java.util.concurrent.ThreadPoolExecutor(
   0,5,8,java.util.concurrent.TimeUnit.SECONDS,new java.util.concurrent.SynchronousQueue<Runnable>());
 ImageView qr;
 TextView hint;
 boolean active,stopped;
 final BeijingTime beijing=new BeijingTime();
 final Runnable renew=new Runnable(){public void run(){
  scanKey="";
  if(active&&server!=null)showQr();
 }};
 protected void onResume(){
  super.onResume();active=true;
  clockFormat.setTimeZone(TimeZone.getTimeZone("Asia/Shanghai"));
  tickClock.run();ui.post(sample);
  if(!stopped){
   if(server==null)pair();
   else if(!currentQr(scanKey))showQr();
  }
 }
 protected void onPause(){active=false;ui.removeCallbacks(tickClock);ui.removeCallbacks(sample);super.onPause();}
 final Runnable retryPair=new Runnable(){public void run(){if(!stopped&&server==null&&!isFinishing())pair();}};
 volatile boolean desk=false;
 public void onWindowFocusChanged(boolean yes){super.onWindowFocusChanged(yes);desk=yes;}
 volatile boolean dialog;
 String foreground(){return foreground(false);}
 String foreground(boolean distinguishHome){
  try{ComponentName top=((ActivityManager)getSystemService(ACTIVITY_SERVICE)).getRunningTasks(1).get(0).topActivity;
   if("com.konka.tvsettings".equals(top.getPackageName())&&top.getClassName().endsWith(".RootActivity"))return "hdmi";
   if("com.ktcp.svideo".equals(top.getPackageName())){
    if(distinguishHome&&top.getClassName().endsWith(".HomeActivity"))return "browse";
    if(top.getClassName().endsWith(".SearchActivity"))return "search";
    if(top.getClassName().contains("AdSplash"))return "ad";
    return "video";
   }
  }catch(Exception ignored){}
  return "other";
 }
 static final String[] buttons={"up","down","left","right","ok","back","plus","minus","chup","chdown","holdL","holdR","release","keep","menu","probe","browseL","browseR"};
 static final int[] codes={19,20,21,22,23,4,24,25,166,167,200,201,202,203,82,204,205,206};
 public static class RemoteIME extends android.inputmethodservice.InputMethodService {
  static volatile RemoteIME instance;
  public void onBindInput(){super.onBindInput();instance=this;}
  public void onUnbindInput(){release();instance=null;super.onUnbindInput();}
  public void onDestroy(){if(instance==this){release();instance=null;}super.onDestroy();}
  public boolean onEvaluateInputViewShown(){return false;}
  static InputConnection channel(){
   RemoteIME ime=instance;
   if(ime==null)return null;
   InputConnection c=ime.getCurrentInputConnection();
   InputBinding b=ime.getCurrentInputBinding();
   return c!=null?c:b==null?null:b.getConnection();
  }
  static int held,repeats;static long begin,expiry;
  static boolean browsing;
  static InputConnection target;
  static final Handler main=new Handler(Looper.getMainLooper());
  static boolean emit(InputConnection c,int action,int code,long start,int repeat){
   try{return c.sendKeyEvent(new KeyEvent(start,SystemClock.uptimeMillis(),action,code,repeat,0,-1,0,repeat==1?128:0,0x101));}
   catch(Exception e){return false;}
  }
  static final Runnable repeat=new Runnable(){public void run(){
   if(held==0)return;
   long now=SystemClock.uptimeMillis();
   if(channel()!=target||now>=expiry||now-begin>=20000){release();return;}
   if(browsing){
    if(!emit(target,0,held,now,0)||!emit(target,1,held,now,0)){release();return;}
   }else if(!emit(target,0,held,begin,++repeats)){release();return;}
   main.postDelayed(this,browsing?270:150);
  }};
  static void release(){
   main.removeCallbacks(repeat);
   if(held!=0&&!browsing)emit(target,1,held,begin,0);
   held=0;target=null;browsing=false;
  }
  static boolean press(int code){
   if(code==202){release();return instance!=null;}
   long now=SystemClock.uptimeMillis();
   if(code==203){if(now>=expiry){release();return false;}expiry=now+850;return held!=0;}
   InputConnection c=channel();
   if(c==null)return false;
   if(code==204)return true;
   release();
   if(code==200||code==201||code==205||code==206){
    browsing=code>=205;
    held=code==200||code==205?21:22;target=c;begin=now;expiry=now+850;repeats=0;
    if(!emit(c,0,held,now,0)||(browsing&&!emit(c,1,held,now,0))){release();return false;}
    main.postDelayed(repeat,380);return true;
   }
   return emit(c,0,code,now,0)&&emit(c,1,code,now,0);
  }
 }
 boolean nativeButton(String key){
  int idx=Arrays.asList(buttons).indexOf(key);
  if(idx>=0&&RemoteIME.instance!=null&&!key.matches("plus|minus|chup|chdown")){
   final int code=codes[idx];
   java.util.concurrent.FutureTask<Boolean> task=new java.util.concurrent.FutureTask<Boolean>(new java.util.concurrent.Callable<Boolean>(){
    public Boolean call(){return RemoteIME.press(code);}
   });
   ui.post(task);try{if(task.get(800,java.util.concurrent.TimeUnit.MILLISECONDS))return true;}catch(Exception e){task.cancel(false);}
  }
  return helper(key);
 }
 boolean helper(String key){
  android.net.LocalSocket link=new android.net.LocalSocket();
  try{
   int pos=Arrays.asList(buttons).indexOf(key);
   int letter=key.length()==1?"ABCDEFGHIJKLMNOPQRSTUVWXYZ1234567890_".indexOf(key):-1;
   if(pos<0&&letter<0)return false;
   link.connect(new android.net.LocalSocketAddress("cn.living.light.keys13"));
   link.setSoTimeout(2200);
   if(link.getPeerCredentials().getUid()!=2000)return false;
   link.getOutputStream().write(letter>=0?100+letter:codes[pos]);
   return link.getInputStream().read()==1;
  }catch(Exception e){return false;}finally{try{link.close();}catch(Exception ignored){}}
 }
 int serial;
 protected void onNewIntent(Intent i){
  super.onNewIntent(i);
  if(i.hasCategory(Intent.CATEGORY_HOME)){
   serial++;
   if(popup!=null)popup.dismiss();
  }
 }
 public void onBackPressed(){if(!tiles.isEmpty())tiles.get(0).requestFocus();}
 void bringHome(){
  ((ActivityManager)getSystemService(ACTIVITY_SERVICE)).moveTaskToFront(getTaskId(),0);
 }
 void afterFocus(final String cmd, final int ticket, final int tries){
  if(ticket!=serial||isFinishing())return;
  if(hasWindowFocus()){action(cmd);return;}
  if(tries==0){toast("请退出信源菜单后再试");return;}
  ui.postDelayed(new Runnable(){public void run(){afterFocus(cmd,ticket,tries-1);}},150);
 }
 final ArrayList<TextView> tiles=new ArrayList<TextView>();
 String navigate(String cmd){
  if(popup!=null&&popup.isShowing()){
   ListView list=popup.getListView();
   if(list==null)return "请先关闭配对窗口";
   int pos=list.getSelectedItemPosition();
   if(cmd.equals("ok")&&pos>=0){list.performItemClick(list.getSelectedView(),pos,list.getItemIdAtPosition(pos));return "打开应用";}
   pos=Math.max(0,Math.min(list.getCount()-1,pos+(cmd.matches("up|left")?-1:1)));
   list.setSelection(pos);return "已选 · "+list.getItemAtPosition(pos);
  }
  if(!hasWindowFocus())return "请先返回轻伴首页";
  int p=tiles.indexOf(getCurrentFocus());
  if(p<0)p=0;
  if(cmd.equals("left")&&p%3>0)p--;
  if(cmd.equals("right")&&p%3<2)p++;
  if(cmd.equals("down")&&p<3)p+=3;
  if(cmd.equals("up")&&p>=3)p-=3;
  TextView item=tiles.get(p);
  if(!item.requestFocus()||!item.isFocused())return "未获取焦点";
  if(cmd.equals("ok"))item.performClick();
  return (cmd.equals("ok")?"打开 · ":"已选 · ")+item.getText().toString().split("\n")[0];
 }
 LinearLayout page; Handler ui=new Handler(); float scale;
 volatile ServerSocket server; volatile String token=""; AlertDialog popup;
 volatile String scanKey="";
 volatile long scanUntil;
 SharedPreferences prefs;
 // Wi-Fi may be reacquired while Tencent is in front. Keep the port and paired browsers.
 final BroadcastReceiver network=new BroadcastReceiver(){
  public void onReceive(Context context,Intent intent){
   if(stopped||isFinishing())return;
   if(server==null||!server.getInetAddress().equals(localAddress()))pair();
  }
 };
 int white=0xfff1f9fa, mint=0xff86efcf, muted=0xffadc3d2;
 int d(int n){return Math.round(n*scale);}
 TextView label(String s,int size,int color){
  TextView t=new TextView(this); t.setText(s);t.setTextSize(0,d(size)); t.setTextColor(color); t.setGravity(Gravity.CENTER_VERTICAL);return t;
 }
 GradientDrawable bg(int color){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(d(22));return g;}
 TextView tile(LinearLayout row,final String cmd,String title,String sub,final int base,int weight){
  final TextView t=label(title+"\n"+sub,27,white);
  tiles.add(t);t.setPadding(d(28),0,d(16),0);t.setFocusableInTouchMode(true);t.setClickable(true);
  t.setOnFocusChangeListener(new View.OnFocusChangeListener(){public void onFocusChange(View v,boolean focus){
   t.setBackgroundDrawable(bg(focus?mint:base));t.setTextColor(focus?0xff073837:white);
  }});
  t.setBackgroundDrawable(bg(base)); t.setOnClickListener(new View.OnClickListener(){public void onClick(View v){action(cmd);}});
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,weight);lp.setMargins(0,0,d(16),0);row.addView(t,lp);return t;
 }
 LinearLayout row(int h){LinearLayout r=new LinearLayout(this);page.addView(r,-1,d(h));return r;}
 public void onCreate(Bundle state){super.onCreate(state);
  prefs=getSharedPreferences("remote",MODE_PRIVATE);
  stopped=prefs.getBoolean("stopped",false);
  scale=getResources().getDisplayMetrics().widthPixels/1280f;
  page=new LinearLayout(this);page.setOrientation(1);page.setPadding(d(70),d(34),d(64),0);
  page.setBackgroundDrawable(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff103b43,0xff0b1b2a,0xff09131d}));
  setContentView(page);
  LinearLayout top=row(45);top.addView(label("轻伴   /   客厅",24,mint),new LinearLayout.LayoutParams(0,-1,1));
  clock=label("",25,white);clock.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);top.addView(clock,d(360),-1);
  page.addView(label("今天想看什么？",48,white),-1,d(101));
  LinearLayout content=row(370);
  LinearLayout left=new LinearLayout(this);left.setOrientation(1);content.addView(left,new LinearLayout.LayoutParams(0,-1,1));
  LinearLayout rail=new LinearLayout(this);rail.setOrientation(1);rail.setGravity(Gravity.CENTER);rail.setBackgroundDrawable(bg(0xff183347));content.addView(rail,d(298),-1);
  qr=new ImageView(this);qr.setScaleType(ImageView.ScaleType.FIT_CENTER);rail.addView(qr,d(244),d(244));
  hint=label("正在连接…",20,mint);hint.setGravity(Gravity.CENTER);rail.addView(hint,-1,d(77));
  LinearLayout a=new LinearLayout(this);left.addView(a,-1,d(190));
  TextView first=tile(a,"source","有线电视","机顶盒",0xff1b6261,1);
  tile(a,"video","腾讯视频","电影与剧集",0xff244977,1);
  tile(a,"apps","全部应用","应用列表",0xff394160,1);
  left.addView(new View(this),-1,d(16));LinearLayout b=new LinearLayout(this);left.addView(b,-1,d(164));
  tile(b,"pair","手机遥控","刷新二维码",0xff183347,1);
  tile(b,"stop","断开遥控","撤销所有配对",0xff183347,1);
  tile(b,"settings","电视设置","网络与系统",0xff183347,1);
  page.addView(new View(this),-1,d(18));
  LinearLayout health=row(100);health.setBackgroundDrawable(bg(0xff142e3e));
  String[] titles={"CPU 占用","可用内存","剩余存储","Wi-Fi 信号","全局按键","运行时间"};
  for(int n=0;n<titles.length;n++){
   LinearLayout cell=new LinearLayout(this);cell.setOrientation(1);cell.setGravity(Gravity.CENTER);
   health.addView(cell,new LinearLayout.LayoutParams(0,-1,1));
   TextView title=label(titles[n],18,muted);title.setGravity(Gravity.CENTER);cell.addView(title,-1,d(31));
   stats[n]=label("—",25,mint);stats[n].setGravity(Gravity.CENTER);cell.addView(stats[n],-1,d(41));
  }
  footer=label("",18,muted);page.addView(footer,-1,d(50));first.requestFocus();
  if(stopped)hint.setText("已断开 · 选手机遥控重连");
  registerReceiver(network,new IntentFilter(android.net.ConnectivityManager.CONNECTIVITY_ACTION));
 }
 public static class Boot extends BroadcastReceiver {
  public void onReceive(Context context,Intent intent){
   if(!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction()))return;
   // KitKat assigns separate tasks to HOME and ordinary explicit launches.
   Intent home=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
   ResolveInfo choice=context.getPackageManager().resolveActivity(home,android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
   if(choice!=null&&choice.activityInfo!=null&&context.getPackageName().equals(choice.activityInfo.packageName)){
    try{context.startActivity(home);return;}catch(ActivityNotFoundException ignored){}
   }
   context.startActivity(new Intent(context,Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
  }
 }
 final TextView[] stats=new TextView[6];
 TextView footer,clock;
 final java.text.SimpleDateFormat clockFormat=new java.text.SimpleDateFormat("HH:mm:ss",Locale.US);
 final Runnable tickClock=new Runnable(){public void run(){
  if(!active)return;
  beijing.refresh();
  long now=beijing.now();
  String time=now!=0?"北京时间  "+clockFormat.format(new Date(now)):
    (beijing.nextRetry()?"请打开手机遥控校时":"北京时间  校时中…");
  if(!time.equals(clock.getText().toString()))clock.setText(time);
  stats[5].setText(android.text.format.DateUtils.formatElapsedTime(SystemClock.elapsedRealtime()/1000));
  ui.postDelayed(this,1000-now%1000);
 }};
 final java.util.concurrent.ExecutorService monitor=java.util.concurrent.Executors.newSingleThreadExecutor();
 long total=-1,idle,lastSample;
 String cpu(){
  try{
   BufferedReader f=new BufferedReader(new FileReader("/proc/stat"));
   String[] parts;
   try{parts=f.readLine().trim().split("\\s+");}finally{f.close();}
   long all=0;
   for(int i=1;i<=8;i++)all+=Long.parseLong(parts[i]);
   long rest=Long.parseLong(parts[4])+Long.parseLong(parts[5]);
   long dt=all-total,di=rest-idle;long now=SystemClock.elapsedRealtime();boolean first=total<0||now-lastSample>9000;lastSample=now;
   total=all;idle=rest;
   if(!first&&dt>0)return Math.max(0,Math.min(100,Math.round(100f*(dt-di)/dt)))+"%";
  }catch(Exception ignored){}
  return total<0?"—":"采样中";
 }
 final Runnable sample=new Runnable(){public void run(){
  if(!active)return;
  monitor.execute(new Runnable(){public void run(){
   final String[] values={cpu(),"—","—","未连接","待恢复"};
   String detail="轻伴 1.9.1";
   try{
    ActivityManager.MemoryInfo mem=new ActivityManager.MemoryInfo();
    ((ActivityManager)getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(mem);
    values[1]=mem.availMem/1048576+" MB";
    StatFs fs=new StatFs(Environment.getDataDirectory().getPath());
    long size=fs.getBlockSize();
    values[2]=String.format(Locale.US,"%.2f GB",size*fs.getAvailableBlocks()/1073741824d);
    AudioManager a=(AudioManager)getSystemService(AUDIO_SERVICE);
    detail+="     ·     总内存 "+mem.totalMem/1048576+" MB     ·     数据分区 "+String.format(Locale.US,"%.2f GB",size*fs.getBlockCount()/1073741824d)+"     ·     音量 "+a.getStreamVolume(3)+"/"+a.getStreamMaxVolume(3);
   }catch(Exception ignored){}
   try{
    android.net.wifi.WifiInfo info=((android.net.wifi.WifiManager)getApplicationContext().getSystemService(WIFI_SERVICE)).getConnectionInfo();
    if(info!=null&&info.getIpAddress()!=0&&info.getRssi()>-127)values[3]=info.getRssi()+" dBm";
   }catch(Exception ignored){}
   if(nativeButton("probe"))values[4]=RemoteIME.instance!=null?"本机就绪":"辅助就绪";
   final String note=detail;
   ui.post(new Runnable(){public void run(){
    if(!active)return;
    for(int i=0;i<values.length;i++)stats[i].setText(values[i]);
    stats[4].setTextColor(values[4].endsWith("就绪")?mint:0xffffcc80);
    footer.setText(note+"     ·     "+(server==null?"遥控未连接":"扫码遥控已开启"));
    ui.removeCallbacks(sample);ui.postDelayed(sample,values[0].equals("采样中")?1000:5000);
   }});
  }});
 }};
 void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
 Intent launch(String pkg){return getPackageManager().getLaunchIntentForPackage(pkg);}
 void action(String c){
  try{
   if(c.equals("pair")){
    stopped=false;prefs.edit().putBoolean("stopped",false).apply();
    if(server==null)pair();else showQr();
    return;
   }
   if(c.equals("stop")){
    stopped=true;stopPair();revokeAll();
    qr.setImageDrawable(null);hint.setText("已断开 · 选手机遥控重连");return;
   }
   if(c.equals("apps")){apps();return;}
   if(c.equals("plus")||c.equals("minus")){
    AudioManager audio=(AudioManager)getSystemService(AUDIO_SERVICE);
    audio.adjustSuggestedStreamVolume(c.equals("plus")?AudioManager.ADJUST_RAISE:AudioManager.ADJUST_LOWER,
      AudioManager.STREAM_MUSIC,AudioManager.FLAG_SHOW_UI|AudioManager.FLAG_VIBRATE);
    return;}
   Intent i=null;
   if(c.equals("source")){sendBroadcast(new Intent("com.konka.GO_TO_TV").setClassName("com.konka.tvsettings","com.konka.tvsettings.TVEventReceiver"));return;}
   if(c.equals("video")){
    ActivityManager am=(ActivityManager)getSystemService(ACTIVITY_SERVICE);
    try{for(ActivityManager.RunningTaskInfo task:am.getRunningTasks(10)){
     if(task.topActivity!=null&&"com.ktcp.svideo".equals(task.topActivity.getPackageName())&&task.numRunning>0){
      am.moveTaskToFront(task.id,0);return;
     }
    }
    }catch(RuntimeException stale){}
    i=launch("com.ktcp.svideo");if(i==null)i=launch("com.ktcp.tvvideo");}
   if(c.equals("settings")){i=launch("com.konka.systemsetting");if(i==null)i=new Intent().setClassName("com.konka.systemsetting","com.konka.settings.common.CommonSettingsActivity");}
   if(i!=null)startActivity(i);else apps();
  }catch(Exception e){toast(c.equals("source")?"请按遥控器「信源」选择机顶盒":"请从康佳主页打开该功能");}
 }
 void apps(){
  final ArrayList<Intent> intents=new ArrayList<Intent>();ArrayList<String> names=new ArrayList<String>();
  HashSet<String> seen=new HashSet<String>();seen.add(getPackageName());seen.add("com.konka.livelauncher");
  for(String cat:new String[]{Intent.CATEGORY_LAUNCHER,"android.intent.category.LEANBACK_LAUNCHER"})
   for(ResolveInfo r:getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat),0)){
    String p=r.activityInfo.packageName;if(!seen.add(p)||!r.activityInfo.exported||p.contains("kkfactory"))continue;
    intents.add(new Intent(Intent.ACTION_MAIN).addCategory(cat).setClassName(p,r.activityInfo.name));names.add(r.loadLabel(getPackageManager()).toString());
   }
  dialog=true;
  popup=new AlertDialog.Builder(this).setTitle("全部应用").setItems(names.toArray(new String[0]),new DialogInterface.OnClickListener(){public void onClick(DialogInterface x,int w){try{startActivity(intents.get(w));}catch(Exception e){toast("无法打开");}}}).show();
  popup.setOnDismissListener(new DialogInterface.OnDismissListener(){public void onDismiss(DialogInterface x){dialog=false;}});
 }
 // A short-lived QR is only needed to add a browser. Keys never appear in the bare URL.
 boolean currentQr(String key){
  return key!=null&&key.length()==36&&key.equals(scanKey)&&SystemClock.elapsedRealtime()<scanUntil;
 }
 boolean remembered(String key){
  return key!=null&&key.length()==36&&prefs.getString("devices","").contains(","+key+",");
 }
 synchronized String enroll(String id,String key){
  if(!id.equals(token)||!currentQr(key))return null;
  String device=UUID.randomUUID().toString();
  String list=prefs.getString("devices",",")+device+",";
  while(list.length()>1+8*37)list=list.substring(37);
  return prefs.edit().putString("devices",list).commit()?device:null;
 }
 synchronized void revokeAll(){prefs.edit().putBoolean("stopped",true).remove("devices").apply();}
 synchronized boolean forgetDevice(String key){
  if(!remembered(key))return false;
  String list=prefs.getString("devices","").replace(","+key+",",",");
  return prefs.edit().putString("devices",list).commit();
 }
 void stopPair(){
  ui.removeCallbacks(renew);ui.removeCallbacks(retryPair);
  token="";scanKey="";ServerSocket old=server;server=null;
  if(old!=null)try{old.close();}catch(Exception ignored){}
 }
 protected void onDestroy(){
  unregisterReceiver(network);beijing.close();monitor.shutdownNow();stopPair();
  web.shutdownNow();ui.removeCallbacksAndMessages(null);super.onDestroy();
 }
 InetAddress localAddress(){
  InetAddress local=null;
  try{
   for(NetworkInterface n:Collections.list(NetworkInterface.getNetworkInterfaces()))
    for(InetAddress ip:Collections.list(n.getInetAddresses()))if(ip instanceof Inet4Address&&ip.isSiteLocalAddress()&&(n.getName().startsWith("wlan")||local==null))local=ip;
  }catch(SocketException ignored){}
  return local;
 }
 void showQr(){
  ui.removeCallbacks(renew);
  try{
   String host=server.getInetAddress().getHostAddress()+":"+server.getLocalPort();
   String key=UUID.randomUUID().toString();
   BitMatrix m=new QRCodeWriter().encode("http://"+host+"/#"+key,BarcodeFormat.QR_CODE,360,360);
   Bitmap bitmap=Bitmap.createBitmap(360,360,Bitmap.Config.RGB_565);
   int[] row=new int[360];
   for(int y=0;y<360;y++){
    for(int x=0;x<360;x++)row[x]=m.get(x,y)?Color.BLACK:Color.WHITE;
    bitmap.setPixels(row,0,360,0,y,360,1);
   }
   scanUntil=SystemClock.elapsedRealtime()+7200000;scanKey=key;
   qr.setImageBitmap(bitmap);hint.setText("扫码后收藏遥控网址\n"+host);
   ui.postDelayed(renew,7200000);
  }catch(Exception e){
   scanKey="";qr.setImageDrawable(null);hint.setText("请选择手机遥控刷新");
  }
 }
 void pair(){
  stopPair();
  try{
   InetAddress local=localAddress();
   if(local==null)throw new IOException();
   final ServerSocket ss=new ServerSocket();server=ss;
   ss.setReuseAddress(true);
   ss.bind(new InetSocketAddress(local,8765),8);
   final String id=UUID.randomUUID().toString();token=id;
   final String host=local.getHostAddress()+":"+ss.getLocalPort();
   if(active)showQr();
   new Thread(new Runnable(){public void run(){while(!ss.isClosed()){
    try{
     final Socket s=ss.accept();
     try{web.execute(new Runnable(){public void run(){
      try{s.setSoTimeout(3000);serve(s,id,host);}catch(Exception ignored){}finally{try{s.close();}catch(IOException ignored){}}
     }});}catch(java.util.concurrent.RejectedExecutionException e){s.close();}
    }catch(IOException ignored){}
   }}}).start();
  }catch(Exception e){stopPair();qr.setImageDrawable(null);hint.setText("等待 Wi-Fi");ui.postDelayed(retryPair,10000);}
 }
 void serve(Socket s,final String id,String host)throws Exception{
  if(!s.getInetAddress().isSiteLocalAddress())return;
  s.setTcpNoDelay(true);
  InputStream in=new BufferedInputStream(s.getInputStream());
  for(int n=0;n<64&&id.equals(token);n++){
  StringBuilder b=new StringBuilder();
  while(b.length()<8192){int ch=in.read();if(ch<0)return;b.append((char)ch);if(ch==10&&b.length()>=4&&b.charAt(b.length()-3)==10)break;}
  String[] lines=b.toString().split("\r\n");String[] req=lines[0].split(" ");
  if(b.length()>=8192)return;
  boolean paired=false,valid=false,powerConfirmed=false,reuse=n<63;
  String key=null;
  long phoneTime=0;
  for(String l:lines){
   String field=l.toLowerCase(Locale.US);
   if(field.startsWith("x-pair:")){
    if(key!=null)return;
    key=l.substring(7).trim();
   }
   if(field.startsWith("x-client-time:")){
    try{phoneTime=Long.parseLong(l.substring(14).trim());}catch(NumberFormatException ignored){}
   }
   if(l.equalsIgnoreCase("Host: "+host))valid=true;
   if(field.equals("x-confirm-power: yes"))powerConfirmed=true;
   if(field.startsWith("transfer-encoding:")||(field.startsWith("content-length:")&&!field.substring(15).trim().equals("0")))return;
   if(field.equals("connection: close"))reuse=false;
  }
  if(!valid||req.length<2||!req[1].startsWith("/")||!id.equals(token))return;
  paired=currentQr(key)||remembered(key);
  String status="200 OK",type="text/plain",msg="已连接 · 轻伴电视";
  final String c=req[1].substring(1);
  if(req[0].equals("GET")&&c.length()==0){
    type="text/html";Scanner scan=new Scanner(getAssets().open("remote.html"),"UTF-8").useDelimiter("\\A");msg=scan.next();scan.close();
  }else if(req[0].equals("GET")&&c.equals("initials.js")){
   type="application/javascript";Scanner js=new Scanner(getAssets().open("initials.js"),"UTF-8").useDelimiter("\\A");msg=js.next();js.close();
  }else if(req[0].equals("POST")&&paired&&c.equals("pair")){
   msg=enroll(id,key);
   if(msg==null){status="403 Forbidden";msg="请重新扫码";}
  }else if(req[0].equals("POST")&&paired&&c.equals("forget")){
   if(forgetDevice(key))msg="已取消这台手机的配对";
   else{status="403 Forbidden";msg="未配对";}
  }else if(req[0].equals("POST")&&paired&&c.equals("ping")){
   beijing.fromPhone(phoneTime);
  }else if(req[0].equals("POST")&&paired&&c.equals("poweroff")){
   if(!powerConfirmed){
    status="403 Forbidden";msg="请先确认关机";
   }else{
    try{
     sendBroadcast(new Intent("com.konka.tv.hotkey.POWER_OFF").setPackage("android"));
     msg="已发送关机请求";
    }catch(SecurityException e){msg="系统拒绝关机，请使用实体遥控器";}
   }
  }else if(req[0].equals("POST")&&paired&&c.equals("state")){
   msg=foreground();
  }else if(req[0].equals("POST")&&paired&&c.matches("menu|resumeAudio")){
   if(!foreground().equals("video"))msg="请先在腾讯视频播放节目";
   else if(c.equals("resumeAudio")){
    ui.post(new Runnable(){public void run(){
     final int ticket=++serial;
     bringHome();
     ui.postDelayed(new Runnable(){public void run(){
      if(id.equals(token)&&ticket==serial&&hasWindowFocus())action("video");
     }},1800);
    }});
    msg="正在返回轻伴并重新打开腾讯视频";
   }else msg=nativeButton(c)?"已发送菜单键":"请恢复全局遥控";
  }else if(req[0].equals("POST")&&paired&&c.matches("grid(up|down|left|right|ok)")){
   msg=foreground().equals("search")&&nativeButton(c.substring(4))?"ok":"请先进入腾讯搜索";
  }else if(req[0].equals("POST")&&paired&&c.matches("holdL|holdR|release|keep")){
   String scene=foreground(true);
   String cmd=scene.equals("browse")&&RemoteIME.instance!=null?c.replace("hold","browse"):c;
   if(c.equals("release")||scene.equals("video")||scene.equals("browse"))msg=nativeButton(cmd)?"已发送":"请检查全局按键服务";
   else msg="长按仅用于腾讯视频播放";
  }else if(req[0].equals("POST")&&paired&&c.matches("home|back|source|video|apps|plus|minus|up|down|left|right|ok")){
   msg="指令已发送";
   final boolean vol=c.matches("plus|minus");
   boolean outside=!desk&&!dialog&&c.matches("up|down|left|right|ok|back");
   if(outside&&c.matches("up|down|left|right")&&foreground().equals("hdmi")){
    if(c.matches("left|right"))msg="有线电视下左右键已停用";
    else msg=nativeButton("ch"+c)?"已发频道键，需机顶盒支持联动":"全局按键未连接";
   }else if((vol||outside)&&nativeButton(c)){
    msg="已发送电视按键";
   }else if(c.matches("up|down|left|right|ok")){
    java.util.concurrent.FutureTask<String> task=new java.util.concurrent.FutureTask<String>(new java.util.concurrent.Callable<String>(){
     public String call(){return id.equals(token)&&!isFinishing()?navigate(c):"请重新配对";}
    });
    ui.post(task);msg=task.get(2,java.util.concurrent.TimeUnit.SECONDS);
   }else ui.post(new Runnable(){public void run(){
    if(!id.equals(token)||isFinishing())return;
    if(popup!=null&&popup.isShowing()&&c.matches("home|source|video|apps"))popup.dismiss();
    if(!c.matches("plus|minus"))serial++;
    if(c.equals("back")){
     if(popup!=null&&popup.isShowing())popup.dismiss();
     else if(!hasWindowFocus())bringHome();
     else onBackPressed();
     return;
    }
    if(c.equals("video")&&hasWindowFocus()){action("video");return;}
    if(c.equals("video")&&foreground().matches("video|ad|search"))return;
    if(c.matches("home|apps|video")){
     bringHome();
     if(!c.equals("home"))afterFocus(c,serial,32);
     return;
    }
    action(c);
   }});
  }else{status="403 Forbidden";msg="未配对";}
  byte[] body=msg.getBytes("UTF-8");
  OutputStream out=new BufferedOutputStream(s.getOutputStream());
  out.write(("HTTP/1.1 "+status+"\r\nContent-Type: "+type+"; charset=utf-8\r\nCache-Control: no-store\r\nX-Frame-Options: DENY\r\nContent-Length: "+body.length+"\r\nConnection: "+(reuse?"keep-alive":"close")+"\r\n\r\n").getBytes("UTF-8"));out.write(body);out.flush();
  if(!reuse)return;
  }
 }
}

import java.awt.image.BufferedImage;
import java.net.*;
import java.io.*;
import javax.imageio.ImageIO;
import com.google.zxing.*;
import com.google.zxing.common.HybridBinarizer;
public class Verify{
 public static void main(String[] args)throws Exception{
 BufferedImage b=ImageIO.read(new File("pair.png"));
 int w=b.getWidth(),h=b.getHeight();
 String t=new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(w,h,b.getRGB(0,0,w,h,null,0,w))))).getText();
 URL u=new URL(t);if(!u.getHost().equals(System.getenv("LITETV_HOST"))||!u.getProtocol().equals("http")||u.getRef()==null)throw new IOException();
 for(String path:args.length>0?args:new String[]{"","bad","ping","right","left","apps","home"}){
 if(path.equals("page"))path="";
 if(path.startsWith("wait")){Thread.sleep(Integer.parseInt(path.substring(4)));continue;}
 boolean confirm=path.equals("confirmShutdown");
 if(confirm)path="poweroff";
 HttpURLConnection c=(HttpURLConnection)new URL(u,"/"+(path.equals("bad")?"ping":path.startsWith("type:")?"type":path)).openConnection();
 if(path.startsWith("type:"))c.setRequestProperty("X-Letters",path.substring(5));
 if(confirm)c.setRequestProperty("X-Confirm-Power","yes");
 if(path.equals("ping"))c.setRequestProperty("X-Client-Time",Long.toString(System.currentTimeMillis()));
 long start=System.nanoTime();
 c.setConnectTimeout(2500);c.setReadTimeout(3500);c.setInstanceFollowRedirects(false);
 if(!path.isEmpty()){c.setRequestMethod("POST");c.setRequestProperty("X-Pair",path.equals("bad")?"wrong":u.getRef());}
 int status=c.getResponseCode();
 BufferedReader response=new BufferedReader(new InputStreamReader(status==200?c.getInputStream():c.getErrorStream(),"UTF-8"));
 String result=response.readLine();String line,html="";
 while((line=response.readLine())!=null)if(path.isEmpty())html+=line;
 response.close();
 if(path.isEmpty()){
  if(status!=200||html.contains("id=play>")||html.contains("id=skip")||!html.contains("id=ok>确定")||!html.contains("id=menu>播放设置")||!html.contains("id=keyboard")||!html.contains("轻伴 1.9")||!html.contains("id=poweroff"))throw new IOException("remote UI mismatch");
  System.out.println("Remote v1.9 UI verified");
 }
 System.out.println(path+" "+status+" "+(path.length()>0?result:"")+" "+((System.nanoTime()-start)/1000000)+"ms");Thread.sleep(path.equals("apps")?1500:150);}
 }
}

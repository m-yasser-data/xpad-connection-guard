package org.xpadguard;
import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
public class MainActivity extends Activity {
 private TextView state, log, status;
 private Button start, stop;
 private final Handler handler = new Handler(Looper.getMainLooper());
 private final Runnable refresh = new Runnable(){public void run(){update();handler.postDelayed(this,2000);}};
 @Override public void onCreate(Bundle b){
 super.onCreate(b);
 getWindow().setStatusBarColor(0xff111827);getWindow().setNavigationBarColor(0xff111827);
 ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
 LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(20),dp(48),dp(20),dp(48));root.setBackgroundColor(0xff111827);root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);scroll.addView(root);setContentView(scroll);
 TextView title=text(root,"XPAD Connection Guard",25);title.setTextDirection(View.TEXT_DIRECTION_LTR);title.setTextColor(0xffa7f3d0);
 text(root,"Infinix XPAD 20 • XBUDS H5 (XE36)",16).setTextDirection(View.TEXT_DIRECTION_LTR);
 text(root,"نسخة تشخيصية 0.2 — Fast Debug — مجانية، بدون روت أو إنترنت أو تعديل الفيرموير.",15);
 status=text(root,"",18);state=text(root,"",15);state.setTextDirection(View.TEXT_DIRECTION_LTR);state.setTextIsSelectable(true);
 start=button(root,"ابدأ مراقبة الاتصال",v->startMonitor());
 stop=button(root,"أوقف المراقبة",v->{stopService(new Intent(this,MonitorService.class));update();});
 text(root,"استعادة الاتصال يدويًا",19);
 button(root,"فتح إعدادات الواي فاي",v->settings(Settings.ACTION_WIFI_SETTINGS));
 button(root,"فتح إعدادات البلوتوث وإعادة توصيل H5",v->settings(Settings.ACTION_BLUETOOTH_SETTINGS));
 button(root,"إعدادات بطارية التطبيق",v->{try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+getPackageName())));}catch(ActivityNotFoundException e){toast("افتح إعدادات التطبيقات يدويًا");}});
 text(root,"سجل الانقطاع (محلي فقط)",19);
 button(root,"مشاركة التقرير النصي",v->share());
 button(root,"مسح السجل",v->{if(MonitorService.running){toast("أوقف المراقبة أولًا");return;}new File(getFilesDir(),MonitorService.LOG).delete();new File(getFilesDir(),MonitorService.LOG+".old").delete();update();});
 log=text(root,"",12);log.setTextDirection(View.TEXT_DIRECTION_LTR);log.setTextIsSelectable(true);log.setTypeface(android.graphics.Typeface.MONOSPACE);
 text(root,"شغّل المراقبة ثم الفيديو أو اللعبة. عند تكرار الفصل، شارك التقرير بعد عودة الاتصال. التطبيق لا يضمن منع الانقطاع أو إصلاح تعريفات النظام.",14);
 }
 private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 private TextView text(LinearLayout r,String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(0xffe5e7eb);t.setPadding(0,dp(8),0,dp(8));r.addView(t,new LinearLayout.LayoutParams(-1,-2));return t;}
 private Button button(LinearLayout r,String s,View.OnClickListener click){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setOnClickListener(click);r.addView(b,new LinearLayout.LayoutParams(-1,-2));return b;}
 private void settings(String action){try{startActivity(new Intent(action));}catch(ActivityNotFoundException e){toast("الإعداد غير متاح");}}
 private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
 private void startMonitor(){
 if(Build.VERSION.SDK_INT>=31&&checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT},10);return;}
 if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED&&!getPreferences(0).getBoolean("asked",false)){getPreferences(0).edit().putBoolean("asked",true).apply();requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},11);return;}
 try{startForegroundService(new Intent(this,MonitorService.class));}catch(RuntimeException e){toast("تعذر بدء الخدمة: "+e.getClass().getSimpleName());}
 }
 @Override public void onRequestPermissionsResult(int code,String[] p,int[] r){super.onRequestPermissionsResult(code,p,r);if(code==10){if(r.length>0&&r[0]==PackageManager.PERMISSION_GRANTED)startMonitor();else toast("صلاحية الأجهزة القريبة لازمة");}else if(code==11)startMonitor();}
 private String read(String name){File f=new File(getFilesDir(),name);if(!f.exists())return "";try(FileInputStream in=new FileInputStream(f);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);return new String(out.toByteArray(),StandardCharsets.UTF_8);}catch(IOException e){return "[Read error]";}}
 private void update(){if(status==null||log==null)return;boolean on=MonitorService.running;status.setText(on?"المراقبة شغالة":"المراقبة متوقفة");start.setEnabled(!on);stop.setEnabled(on);state.setText(on?getSharedPreferences(MonitorService.PREF,0).getString("state","Waiting..."):"—");String s=read(MonitorService.LOG);log.setText(s.isEmpty()?"لا توجد أحداث بعد":s.substring(Math.max(0,s.length()-8000)));}
 private void share(){String s=read(MonitorService.LOG+".old")+read(MonitorService.LOG);if(s.isEmpty()){toast("ابدأ المراقبة أولًا");return;}if(s.length()>50000)s=s.substring(s.length()-50000);Intent i=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT,"XPAD Guard diagnostic report").putExtra(Intent.EXTRA_TEXT,s);startActivity(Intent.createChooser(i,"مشاركة التقرير"));}
 @Override protected void onResume(){super.onResume();handler.post(refresh);}
 @Override protected void onPause(){handler.removeCallbacks(refresh);super.onPause();}
}

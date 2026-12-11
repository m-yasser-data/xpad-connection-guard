package org.xpadguard;
import android.app.*;
import android.bluetooth.*;
import android.content.*;
import android.net.*;
import android.net.wifi.WifiManager;
import android.os.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
public class MonitorService extends Service {
 static final String PREF="guard",LOG="events.txt",ACTION_STOP="org.xpadguard.STOP";
 static volatile boolean running=false;
 private final Handler handler=new Handler(Looper.getMainLooper());
 private final SimpleDateFormat clock=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z",Locale.US);
 private WifiManager wifi; private BluetoothAdapter bt; private BluetoothA2dp a2dp; private ConnectivityManager cm; private NotificationManager nm;
 private boolean receiverRegistered,networkRegistered,initialized,hadWifi,hadBt;
 private long lastWifiLoss=-1,lastBtLoss=-1,lastWarning=-1;
 private String previous="";
 private final BluetoothProfile.ServiceListener listener=new BluetoothProfile.ServiceListener(){
 public void onServiceConnected(int p,BluetoothProfile proxy){if(running){a2dp=(BluetoothA2dp)proxy;snapshot("audio profile");}else if(bt!=null)bt.closeProfileProxy(p,proxy);}
 public void onServiceDisconnected(int p){a2dp=null;}
 };
 private final Runnable poll=new Runnable(){public void run(){snapshot("poll");handler.postDelayed(this,3000);}};
 private final BroadcastReceiver receiver=new BroadcastReceiver(){public void onReceive(Context c,Intent i){
 String action=i.getAction();
 if(WifiManager.WIFI_STATE_CHANGED_ACTION.equals(action))record("Wi-Fi adapter event: "+wifiState(i.getIntExtra(WifiManager.EXTRA_WIFI_STATE,-1)));
 else if(BluetoothAdapter.ACTION_STATE_CHANGED.equals(action))record("Bluetooth adapter event: "+btState(i.getIntExtra(BluetoothAdapter.EXTRA_STATE,-1)));
 else if(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED.equals(action))record("A2DP event: "+profile(i.getIntExtra(BluetoothProfile.EXTRA_STATE,-1)));
 else if(BluetoothDevice.ACTION_ACL_DISCONNECTED.equals(action))record("Bluetooth device link disconnected");
 else if(BluetoothDevice.ACTION_ACL_CONNECTED.equals(action))record("Bluetooth device link connected");
 snapshot("broadcast");
 }};
 private final ConnectivityManager.NetworkCallback network=new ConnectivityManager.NetworkCallback(){
 public void onAvailable(Network n){handler.post(()->{if(running){record("Wi-Fi network available");snapshot("network");}});}
 public void onLost(Network n){handler.post(()->{if(running){record("Wi-Fi network lost");snapshot("network");}});}
 public void onCapabilitiesChanged(Network n,NetworkCapabilities c){handler.post(()->{if(running)snapshot("network");});}
 };
 @Override public void onCreate(){super.onCreate();wifi=(WifiManager)getApplicationContext().getSystemService(WIFI_SERVICE);BluetoothManager bm=getSystemService(BluetoothManager.class);bt=bm==null?null:bm.getAdapter();cm=getSystemService(ConnectivityManager.class);nm=getSystemService(NotificationManager.class);nm.createNotificationChannel(new NotificationChannel("guard","مراقبة الاتصال",NotificationManager.IMPORTANCE_LOW));nm.createNotificationChannel(new NotificationChannel("alerts","تنبيهات الانقطاع",NotificationManager.IMPORTANCE_DEFAULT));}
 @Override public int onStartCommand(Intent i,int flags,int id){
 if(i!=null&&ACTION_STOP.equals(i.getAction())){stopSelf();return START_NOT_STICKY;}if(running)return START_NOT_STICKY;
 try{startForeground(1,notification("guard","مراقبة الاتصال شغالة","اضغط لفتح أدوات التشخيص",true));}catch(SecurityException e){stopSelf();return START_NOT_STICKY;}
 running=true;record("Monitoring started; "+Build.MANUFACTURER+" "+Build.MODEL+"; Android "+Build.VERSION.RELEASE+"; build "+Build.DISPLAY);
 IntentFilter f=new IntentFilter();f.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);f.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);f.addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED);f.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);f.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
 try{if(Build.VERSION.SDK_INT>=33)registerReceiver(receiver,f,Context.RECEIVER_EXPORTED);else registerReceiver(receiver,f);receiverRegistered=true;}catch(RuntimeException e){record("Broadcast registration unavailable: "+e.getClass().getSimpleName());}
 try{cm.registerNetworkCallback(new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(),network);networkRegistered=true;}catch(RuntimeException e){record("Network callback unavailable: "+e.getClass().getSimpleName());}
 try{if(bt!=null)bt.getProfileProxy(this,listener,BluetoothProfile.A2DP);}catch(RuntimeException ignored){}
 handler.post(poll);return START_NOT_STICKY;
 }
 private Notification notification(String channel,String title,String body,boolean ongoing){
 int flags=PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT;
 PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),flags);
 PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,MonitorService.class).setAction(ACTION_STOP),flags);
 Notification.Builder b=new Notification.Builder(this,channel).setSmallIcon(android.R.drawable.stat_notify_sync).setContentTitle(title).setContentText(body).setContentIntent(open).setOngoing(ongoing).setOnlyAlertOnce(true);
 if(ongoing)b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,"إيقاف",stop).build());return b.build();
 }
 private void snapshot(String trigger){
 if(!running)return;int w=-1,b=-1,a=-1;boolean wifiNetwork=false,valid=false,known=false;
 try{w=wifi.getWifiState();}catch(RuntimeException ignored){}
 try{if(bt!=null){b=bt.getState();a=bt.getProfileConnectionState(BluetoothProfile.A2DP);}}catch(RuntimeException ignored){}
 try{for(Network n:cm.getAllNetworks()){NetworkCapabilities caps=cm.getNetworkCapabilities(n);if(caps!=null&&caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)){wifiNetwork=true;valid|=caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);}}known=true;}catch(RuntimeException ignored){}
 String audio="unknown";try{if(a2dp!=null){List<String> names=new ArrayList<>();for(BluetoothDevice d:a2dp.getConnectedDevices()){String name=d.getName();names.add(name==null?"unnamed":name.replaceAll("[\\r\\n]"," "));}audio=names.isEmpty()?"none":String.join(", ",names);}}catch(RuntimeException ignored){}
 String band="unknown";try{int freq=wifi.getConnectionInfo().getFrequency();if(wifiNetwork&&freq>0)band=freq+" MHz";}catch(RuntimeException ignored){}
 String state="Wi-Fi="+wifiState(w)+" | Wi-Fi network="+(known?wifiNetwork:"unknown")+" | Internet validated="+(known?valid:"unknown")+" | Bluetooth="+btState(b)+" | A2DP="+profile(a)+" | Audio device="+audio+" | Wi-Fi frequency="+band;
 if(!state.equals(previous)){record(trigger+": "+state);previous=state;}getSharedPreferences(PREF,MODE_PRIVATE).edit().putString("state",state).apply();
 boolean wifiUp=wifiNetwork&&w==WifiManager.WIFI_STATE_ENABLED,btUp=b==BluetoothAdapter.STATE_ON&&a==BluetoothProfile.STATE_CONNECTED;
 if(!known||w==-1||b==-1||a==-1){initialized=false;lastWifiLoss=lastBtLoss=-1;return;}
 long now=SystemClock.elapsedRealtime();
 if(initialized){if(hadWifi&&!wifiUp){lastWifiLoss=now;record("Wi-Fi link loss detected");}if(hadBt&&!btUp){lastBtLoss=now;record("Bluetooth audio link loss detected");}
 if(lastWifiLoss>=0&&lastBtLoss>=0&&Math.abs(lastWifiLoss-lastBtLoss)<=10000&&(lastWarning<0||now-lastWarning>30000)){lastWarning=now;record("CORRELATED LOSS: Wi-Fi and A2DP within 10 seconds; cause unknown");try{nm.notify(2,notification("alerts","انقطاع الواي فاي والسماعة","تم تسجيل الحدث. اضغط لفتح أدوات الاستعادة.",false));}catch(RuntimeException ignored){}}}
 if(lastWifiLoss>=0&&now-lastWifiLoss>10000)lastWifiLoss=-1;if(lastBtLoss>=0&&now-lastBtLoss>10000)lastBtLoss=-1;initialized=true;hadWifi=wifiUp;hadBt=btUp;
 }
 private static String wifiState(int n){switch(n){case 0:return "DISABLING";case 1:return "OFF";case 2:return "ENABLING";case 3:return "ON";default:return "UNKNOWN";}}
 private static String btState(int n){switch(n){case 10:return "OFF";case 11:return "TURNING_ON";case 12:return "ON";case 13:return "TURNING_OFF";default:return "UNKNOWN";}}
 private static String profile(int n){switch(n){case 0:return "DISCONNECTED";case 1:return "CONNECTING";case 2:return "CONNECTED";case 3:return "DISCONNECTING";default:return "UNKNOWN";}}
 private void record(String msg){File file=new File(getFilesDir(),LOG);if(file.length()>256*1024){File old=new File(getFilesDir(),LOG+".old");if(old.exists())old.delete();file.renameTo(old);}try(FileOutputStream out=new FileOutputStream(file,true)){out.write((clock.format(new Date())+" | "+msg+"\n").getBytes(StandardCharsets.UTF_8));}catch(IOException ignored){}}
 @Override public void onDestroy(){handler.removeCallbacksAndMessages(null);if(a2dp!=null&&bt!=null){try{bt.closeProfileProxy(BluetoothProfile.A2DP,a2dp);}catch(RuntimeException ignored){}a2dp=null;}if(receiverRegistered)unregisterReceiver(receiver);if(networkRegistered)cm.unregisterNetworkCallback(network);if(running)record("Monitoring stopped");running=false;stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
 @Override public IBinder onBind(Intent i){return null;}
}

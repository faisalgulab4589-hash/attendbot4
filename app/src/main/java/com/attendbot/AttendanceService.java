package com.attendbot;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.net.*;
import android.net.wifi.WifiManager;
import android.os.*;
import android.provider.Settings;
import android.util.Log;
import androidx.core.app.NotificationCompat;

public class AttendanceService extends Service {
    static final String TAG = "AttendService";
    static final String CH  = "attendbot_ch";
    Handler handler;
    SharedPreferences prefs;
    String mode = "checkin";

    @Override public void onCreate() {
        super.onCreate();
        prefs   = getSharedPreferences("AttendBot", MODE_PRIVATE);
        handler = new Handler(Looper.getMainLooper());
        makeChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && intent.getStringExtra("mode") != null)
            mode = intent.getStringExtra("mode");
        String lbl = mode.equals("checkin") ? "CHECK IN" : "CHECK OUT";
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(1, notif("AttendBot", lbl + " preparing..."),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        } else {
            startForeground(1, notif("AttendBot", lbl + " preparing..."));
        }
        handler.postDelayed(this::fixNetwork, 300);
        return START_NOT_STICKY;
    }

    void fixNetwork() {
        upd("Checking network...");
        if (isFlightOn()) {
            upd("Turning off flight mode...");
            turnOffFlight();
            handler.postDelayed(this::enableWifi, 2500);
        } else if (!hasInternet()) {
            upd("Turning on internet...");
            enableWifi();
            waitNet(0);
        } else {
            launch();
        }
    }

    void enableWifi() {
        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
            if (wm != null && !wm.isWifiEnabled()) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    wm.setWifiEnabled(true);
                } else {
                    Intent panel = new Intent(Settings.Panel.ACTION_WIFI);
                    panel.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(panel);
                }
            }
        } catch (Exception e) { Log.e(TAG, "wifi: " + e.getMessage()); }
    }

    void waitNet(int tries) {
        if (tries > 12) { launch(); return; }
        if (hasInternet()) { launch(); return; }
        handler.postDelayed(() -> waitNet(tries + 1), 1000);
    }

    void launch() {
        upd(mode.equals("checkin") ? "Opening CHECK IN..." : "Opening CHECK OUT...");
        boolean hasMacro = !prefs.getString(
            mode.equals("checkin") ? "macro_checkin" : "macro_checkout", "").isEmpty();
        Intent i = new Intent(this, AttendanceWebActivity.class);
        i.putExtra("mode", mode);
        i.putExtra("hasMacro", hasMacro);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(i);
        handler.postDelayed(this::stopSelf, 1500);
    }

    void turnOffFlight() {
        try {
            Settings.Global.putInt(getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0);
            sendBroadcast(new Intent(Intent.ACTION_AIRPLANE_MODE_CHANGED).putExtra("state", false));
        } catch (Exception e) {
            try {
                Intent s = new Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS);
                s.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(s);
            } catch (Exception ignored) {}
        }
    }

    boolean isFlightOn() {
        return Settings.Global.getInt(getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) != 0;
    }

    boolean hasInternet() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        if (cm == null) return false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Network n = cm.getActiveNetwork();
            if (n == null) return false;
            NetworkCapabilities nc = cm.getNetworkCapabilities(n);
            return nc != null && (nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                || nc.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR));
        } else {
            NetworkInfo ni = cm.getActiveNetworkInfo();
            return ni != null && ni.isConnected();
        }
    }

    void makeChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(CH, "AttendBot", NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(ch);
        }
    }

    Notification notif(String t, String b) {
        return new NotificationCompat.Builder(this, CH)
            .setContentTitle(t).setContentText(b)
            .setSmallIcon(android.R.drawable.ic_menu_today)
            .setPriority(NotificationCompat.PRIORITY_LOW).build();
    }

    void upd(String txt) {
        ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify(1, notif("AttendBot", txt));
    }

    @Override public IBinder onBind(Intent i) { return null; }
}

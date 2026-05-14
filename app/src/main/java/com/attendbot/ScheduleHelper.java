package com.attendbot;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;
import java.util.Calendar;

public class ScheduleHelper {
    static final String TAG = "ScheduleHelper";

    public static void scheduleAlarms(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences("AttendBot", Context.MODE_PRIVATE);
        int inH24  = to24(p.getInt("inHour",8),  p.getBoolean("inPm",false));
        int inM    = p.getInt("inMin",30);
        int outH24 = to24(p.getInt("outHour",5), p.getBoolean("outPm",true));
        int outM   = p.getInt("outMin",0);

        long inMs  = nextMs(inH24,  inM);
        long outMs = nextMs(outH24, outM);

        setExact(ctx, inMs,  "com.attendbot.CHECKIN_ALARM",  100);
        setExact(ctx, outMs, "com.attendbot.CHECKOUT_ALARM", 101);
        p.edit().putLong("nextInMs",inMs).putLong("nextOutMs",outMs).apply();
        Log.d(TAG,"Alarms set: IN="+inH24+":"+inM+" OUT="+outH24+":"+outM);
    }

    public static void cancelAlarms(Context ctx) {
        cancel(ctx,"com.attendbot.CHECKIN_ALARM",100);
        cancel(ctx,"com.attendbot.CHECKOUT_ALARM",101);
    }

    public static void reschedule(Context ctx, String mode) {
        SharedPreferences p = ctx.getSharedPreferences("AttendBot",Context.MODE_PRIVATE);
        if (!p.getBoolean("alarmEnabled",false)) return;
        if (mode.equals("checkin")) {
            long ms = tomorrowMs(to24(p.getInt("inHour",8),p.getBoolean("inPm",false)), p.getInt("inMin",30));
            setExact(ctx, ms, "com.attendbot.CHECKIN_ALARM", 100);
            p.edit().putLong("nextInMs",ms).apply();
        } else {
            long ms = tomorrowMs(to24(p.getInt("outHour",5),p.getBoolean("outPm",true)), p.getInt("outMin",0));
            setExact(ctx, ms, "com.attendbot.CHECKOUT_ALARM", 101);
            p.edit().putLong("nextOutMs",ms).apply();
        }
    }

    static long nextMs(int h, int m) {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY,h); c.set(Calendar.MINUTE,m);
        c.set(Calendar.SECOND,0); c.set(Calendar.MILLISECOND,0);
        if (c.getTimeInMillis() <= System.currentTimeMillis()) c.add(Calendar.DAY_OF_YEAR,1);
        return c.getTimeInMillis();
    }

    static long tomorrowMs(int h, int m) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR,1);
        c.set(Calendar.HOUR_OF_DAY,h); c.set(Calendar.MINUTE,m);
        c.set(Calendar.SECOND,0); c.set(Calendar.MILLISECOND,0);
        return c.getTimeInMillis();
    }

    static void setExact(Context ctx, long ms, String action, int req) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Intent i = new Intent(ctx, AlarmReceiver.class); i.setAction(action);
        PendingIntent pi = PendingIntent.getBroadcast(ctx, req, i,
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,ms,pi);
                else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,ms,pi);
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,ms,pi);
            } else { am.setExact(AlarmManager.RTC_WAKEUP,ms,pi); }
        } catch(Exception e){ Log.e(TAG,"setExact:"+e.getMessage()); }
    }

    static void cancel(Context ctx, String action, int req) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am==null) return;
        Intent i = new Intent(ctx,AlarmReceiver.class); i.setAction(action);
        PendingIntent pi = PendingIntent.getBroadcast(ctx,req,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        am.cancel(pi);
    }

    public static int to24(int h12, boolean pm) {
        if (!pm) return (h12==12)?0:h12;
        return (h12==12)?12:h12+12;
    }
}

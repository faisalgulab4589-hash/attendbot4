package com.attendbot;
import android.content.*;
import android.os.Build;
import android.util.Log;

public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        String action = intent.getAction();
        if (action == null) return;
        Log.d("AlarmReceiver", "Received: " + action);

        if (action.equals(Intent.ACTION_BOOT_COMPLETED)) {
            SharedPreferences p = ctx.getSharedPreferences("AttendBot", Context.MODE_PRIVATE);
            if (p.getBoolean("alarmEnabled", false)) ScheduleHelper.scheduleAlarms(ctx);
            return;
        }
        String mode = action.equals("com.attendbot.CHECKOUT_ALARM") ? "checkout" : "checkin";
        ScheduleHelper.reschedule(ctx, mode);
        Intent si = new Intent(ctx, AttendanceService.class);
        si.putExtra("mode", mode);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ctx.startForegroundService(si);
        else ctx.startService(si);
    }
}

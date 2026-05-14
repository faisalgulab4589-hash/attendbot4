package com.attendbot;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends AppCompatActivity {

    SharedPreferences prefs;
    EditText etUrl, etEmail, etPassword;
    TextView tvStatus, tvLast, tvNextIn, tvNextOut;
    TextView tvMacroIn, tvMacroOut, tvBrowserName;
    Switch swAlarm;
    LinearLayout llHistory;
    int inH=8, inM=30; boolean inPm=false;
    int outH=5, outM=0; boolean outPm=true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("AttendBot", MODE_PRIVATE);
        setContentView(buildLayout());
        loadPrefs();
        refreshUI();
        askPerms();
        checkBattery();
    }

    // ═══════════════════════════════════════════════════════════
    //  BUILD LAYOUT
    // ═══════════════════════════════════════════════════════════
    View buildLayout() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFFF0F7F2);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(0,0,0,px(30));
        sv.addView(root);

        // ── HEADER ──────────────────────────────────────────────
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setBackgroundColor(0xFF1B5E20);
        header.setPadding(px(20), px(44), px(20), px(22));

        // Logo row
        LinearLayout logoRow = new LinearLayout(this);
        logoRow.setOrientation(LinearLayout.HORIZONTAL);
        logoRow.setGravity(Gravity.CENTER_VERTICAL);
        logoRow.setLayoutParams(fw());

        // Logo circle
        TextView logo = new TextView(this);
        logo.setText("A");
        logo.setTextColor(0xFF1B5E20);
        logo.setTextSize(22);
        logo.setTypeface(null, android.graphics.Typeface.BOLD);
        logo.setGravity(Gravity.CENTER);
        logo.setBackgroundResource(0);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(px(48), px(48));
        logoLp.setMarginEnd(px(12));
        logo.setLayoutParams(logoLp);
        logo.setBackground(circle(0xFF4CAF50));

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setLayoutParams(wt(1f));
        TextView appName = tv("AttendBot", 20, 0xFFFFFFFF, true);
        tvStatus = tv("Bot OFF", 12, 0xFF80CBC4, false);
        titleCol.addView(appName);
        titleCol.addView(tvStatus);

        // ON/OFF badge
        swAlarm = new Switch(this);
        swAlarm.setTextOff("OFF");
        swAlarm.setTextOn("ON");
        swAlarm.setTextColor(0xFFFFFFFF);

        logoRow.addView(logo);
        logoRow.addView(titleCol);
        logoRow.addView(swAlarm);
        header.addView(logoRow);

        // Status pills row
        LinearLayout pillRow = new LinearLayout(this);
        pillRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams prLp = new LinearLayout.LayoutParams(fw());
        prLp.topMargin = px(12);
        pillRow.setLayoutParams(prLp);

        LinearLayout inPill  = pill(0xFF2E7D32);
        LinearLayout outPill = pill(0xFFC62828);
        inPill.setLayoutParams(wt(1f));
        LinearLayout.LayoutParams outPillLp = wt(1f);
        outPillLp.setMarginStart(px(8));
        outPill.setLayoutParams(outPillLp);

        tvNextIn  = tv("IN: --:--", 11, 0xFFFFFFFF, true);
        tvNextOut = tv("OUT: --:--", 11, 0xFFFFFFFF, true);
        tvLast    = tv("Last: --", 10, 0xFFB2DFDB, false);

        inPill.addView(tv("CHECK IN", 9, 0xFF80CBC4, false));
        inPill.addView(tvNextIn);
        outPill.addView(tv("CHECK OUT", 9, 0xFFEF9A9A, false));
        outPill.addView(tvNextOut);
        pillRow.addView(inPill);
        pillRow.addView(outPill);
        header.addView(pillRow);

        LinearLayout.LayoutParams lastLp = new LinearLayout.LayoutParams(fw());
        lastLp.topMargin = px(6);
        tvLast.setLayoutParams(lastLp);
        header.addView(tvLast);

        root.addView(header);

        // ── BODY ────────────────────────────────────────────────
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(px(14), px(14), px(14), 0);
        root.addView(body);

        // ── SECTION: Website ──
        body.addView(secHead("Website URL"));
        LinearLayout urlCard = card();
        etUrl = field("https://lms.gims.tech/", false);
        urlCard.addView(fieldRow("🌐", etUrl));
        body.addView(urlCard);

        // ── SECTION: Login ──
        body.addView(secHead("Login Details"));
        LinearLayout loginCard = card();
        etEmail    = field("Email address", false);
        etPassword = field("Password", true);
        etEmail.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            | android.text.InputType.TYPE_CLASS_TEXT);
        loginCard.addView(fieldRow("✉", etEmail));
        loginCard.addView(div());
        loginCard.addView(fieldRow("🔑", etPassword));
        loginCard.addView(gap(6));
        loginCard.addView(note("Saved only on your device"));
        body.addView(loginCard);

        // ── SECTION: Browser ──
        body.addView(secHead("Select Browser"));
        LinearLayout browserCard = card();
        LinearLayout bRow = new LinearLayout(this); bRow.setOrientation(LinearLayout.HORIZONTAL);
        bRow.setGravity(Gravity.CENTER_VERTICAL); bRow.setLayoutParams(fw());
        tvBrowserName = tv("No browser selected", 13, 0xFF666666, false);
        tvBrowserName.setLayoutParams(wt(1f));
        Button btnBrowser = actionBtn("Choose", 0xFF1565C0);
        bRow.addView(tvBrowserName);
        bRow.addView(btnBrowser);
        browserCard.addView(bRow);
        browserCard.addView(gap(4));
        browserCard.addView(note("AttendBot will open website inside selected browser"));
        body.addView(browserCard);
        btnBrowser.setOnClickListener(v -> pickBrowser());

        // ── SECTION: Macro ──
        body.addView(secHead("Macro (Record Once, Replay Always)"));
        LinearLayout macroCard = card();

        // CHECK IN macro row
        LinearLayout inMacRow = macroRow("CHECK IN", true);
        // CHECK OUT macro row
        LinearLayout outMacRow = macroRow("CHECK OUT", false);

        macroCard.addView(inMacRow);
        macroCard.addView(div());
        macroCard.addView(outMacRow);
        macroCard.addView(gap(6));
        macroCard.addView(note("Record your actions once. Bot will replay them automatically."));
        body.addView(macroCard);

        // ── SECTION: Time ──
        body.addView(secHead("Auto Timing (12-Hour)"));
        LinearLayout timeCard = card();

        LinearLayout inTimeRow  = new LinearLayout(this);
        inTimeRow.setOrientation(LinearLayout.HORIZONTAL);
        inTimeRow.setGravity(Gravity.CENTER_VERTICAL);
        inTimeRow.setLayoutParams(fw());
        TextView inLbl = tv("CHECK IN", 13, 0xFF2E7D32, true);
        inLbl.setLayoutParams(wt(1f));
        Button btnInTime = new Button(this);
        btnInTime.setId(View.generateViewId());
        btnInTime.setBackgroundColor(0xFF2E7D32);
        btnInTime.setTextColor(0xFFFFFFFF);
        btnInTime.setTextSize(13);
        btnInTime.setPadding(px(14),px(6),px(14),px(6));
        inTimeRow.addView(inLbl);
        inTimeRow.addView(btnInTime);
        timeCard.addView(inTimeRow);
        timeCard.addView(gap(10));

        LinearLayout outTimeRow = new LinearLayout(this);
        outTimeRow.setOrientation(LinearLayout.HORIZONTAL);
        outTimeRow.setGravity(Gravity.CENTER_VERTICAL);
        outTimeRow.setLayoutParams(fw());
        TextView outLbl = tv("CHECK OUT", 13, 0xFFC62828, true);
        outLbl.setLayoutParams(wt(1f));
        Button btnOutTime = new Button(this);
        btnOutTime.setBackgroundColor(0xFFC62828);
        btnOutTime.setTextColor(0xFFFFFFFF);
        btnOutTime.setTextSize(13);
        btnOutTime.setPadding(px(14),px(6),px(14),px(6));
        outTimeRow.addView(outLbl);
        outTimeRow.addView(btnOutTime);
        timeCard.addView(outTimeRow);
        timeCard.addView(gap(6));
        timeCard.addView(note("Bot will automatically attend at these times every day"));
        body.addView(timeCard);
        refreshTimeBtns(btnInTime, btnOutTime);
        btnInTime.setOnClickListener(v  -> showTimePicker(true,  btnInTime,  btnOutTime));
        btnOutTime.setOnClickListener(v -> showTimePicker(false, btnInTime, btnOutTime));

        // ── SECTION: Auto alarm toggle ──
        body.addView(secHead("Auto Bot"));
        LinearLayout autoCard = card();
        LinearLayout autoRow = new LinearLayout(this);
        autoRow.setOrientation(LinearLayout.HORIZONTAL);
        autoRow.setGravity(Gravity.CENTER_VERTICAL);
        autoRow.setLayoutParams(fw());
        LinearLayout autoInfo = new LinearLayout(this);
        autoInfo.setOrientation(LinearLayout.VERTICAL);
        autoInfo.setLayoutParams(wt(1f));
        autoInfo.addView(tv("Enable Auto Attendance", 14, 0xFF1B2E1B, true));
        autoInfo.addView(tv("Works even if app is closed", 11, 0xFF777777, false));
        Switch swAuto2 = new Switch(this);
        swAuto2.setChecked(prefs.getBoolean("alarmEnabled", false));
        autoRow.addView(autoInfo);
        autoRow.addView(swAuto2);
        autoCard.addView(autoRow);
        autoCard.addView(gap(4));
        autoCard.addView(note("Internet & flight mode handled automatically"));
        body.addView(autoCard);
        swAuto2.setOnCheckedChangeListener((b, on) -> toggleAlarm(on));
        swAlarm.setOnCheckedChangeListener((b, on) -> { swAuto2.setChecked(on); });
        swAuto2.setOnCheckedChangeListener((b, on) -> { swAlarm.setChecked(on); toggleAlarm(on); });

        // ── SAVE BUTTON ──
        body.addView(gap(10));
        Button btnSave = new Button(this);
        btnSave.setText("Save Settings");
        btnSave.setTextColor(0xFFFFFFFF);
        btnSave.setTextSize(15);
        btnSave.setTypeface(null, android.graphics.Typeface.BOLD);
        btnSave.setBackgroundColor(0xFF1B5E20);
        btnSave.setLayoutParams(fw());
        btnSave.setPadding(0,px(4),0,px(4));
        body.addView(btnSave);
        btnSave.setOnClickListener(v -> saveAndToast());

        // ── MANUAL BUTTONS ──
        body.addView(gap(10));
        body.addView(secHead("Manual Attendance"));
        LinearLayout manualRow = new LinearLayout(this);
        manualRow.setOrientation(LinearLayout.HORIZONTAL);
        manualRow.setLayoutParams(fw());
        Button btnManIn  = bigColorBtn("✅  CHECK IN",  0xFF1B5E20);
        Button btnManOut = bigColorBtn("🚪  CHECK OUT", 0xFFB71C1C);
        btnManIn.setLayoutParams(wt(1f));
        LinearLayout.LayoutParams outBtnLp = wt(1f);
        outBtnLp.setMarginStart(px(8));
        btnManOut.setLayoutParams(outBtnLp);
        manualRow.addView(btnManIn);
        manualRow.addView(btnManOut);
        body.addView(manualRow);
        btnManIn.setOnClickListener(v  -> runNow("checkin"));
        btnManOut.setOnClickListener(v -> runNow("checkout"));

        // ── HISTORY ──
        body.addView(gap(12));
        body.addView(secHead("Attendance History"));
        llHistory = new LinearLayout(this);
        llHistory.setOrientation(LinearLayout.VERTICAL);
        llHistory.setBackgroundColor(0xFFFFFFFF);
        llHistory.setPadding(px(14),px(10),px(14),px(10));
        body.addView(llHistory);

        return sv;
    }

    // ── Macro row builder ────────────────────────────────────────
    LinearLayout macroRow(String label, boolean isIn) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setLayoutParams(fw());
        row.setPadding(0, px(4), 0, px(4));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setLayoutParams(wt(1f));
        info.addView(tv(label + " Macro", 13, 0xFF222222, true));
        TextView status = tv("Not recorded yet", 11, 0xFFE65100, false);
        info.addView(status);
        if (isIn) tvMacroIn = status; else tvMacroOut = status;

        Button btnRec  = actionBtn("⏺ Record", 0xFF1565C0);
        Button btnPlay = actionBtn("▶ Play",   0xFF2E7D32);
        LinearLayout.LayoutParams playLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        playLp.setMarginStart(px(6));
        btnPlay.setLayoutParams(playLp);

        row.addView(info);
        row.addView(btnRec);
        row.addView(btnPlay);

        String mode = isIn ? "checkin" : "checkout";
        btnRec.setOnClickListener(v  -> confirmRecord(mode));
        btnPlay.setOnClickListener(v -> {
            if (!hasMacro(mode)) {
                toast("Record " + label + " macro first");
                return;
            }
            runNow(mode);
        });
        return row;
    }

    // ── Browser picker ───────────────────────────────────────────
    void pickBrowser() {
        Intent probe = new Intent(Intent.ACTION_VIEW, Uri.parse("https://google.com"));
        PackageManager pm = getPackageManager();
        List<ResolveInfo> list = pm.queryIntentActivities(probe, PackageManager.MATCH_ALL);

        Map<String,ResolveInfo> unique = new LinkedHashMap<>();
        for (ResolveInfo ri : list) unique.put(ri.activityInfo.packageName, ri);
        List<ResolveInfo> browsers = new ArrayList<>(unique.values());

        if (browsers.isEmpty()) { toast("No browsers found"); return; }

        String[] names = new String[browsers.size()];
        for (int i=0;i<browsers.size();i++) names[i] = browsers.get(i).loadLabel(pm).toString();

        new AlertDialog.Builder(this)
            .setTitle("Select Browser")
            .setItems(names, (d,w) -> {
                String pkg  = browsers.get(w).activityInfo.packageName;
                String name = browsers.get(w).loadLabel(pm).toString();
                prefs.edit().putString("browserPkg",pkg).putString("browserName",name).apply();
                tvBrowserName.setText("✓  " + name);
                tvBrowserName.setTextColor(0xFF1B5E20);
                toast(name + " selected");
            }).show();
    }

    // ── Time picker (12-hour with AM/PM) ─────────────────────────
    void showTimePicker(boolean isIn, Button btnIn, Button btnOut) {
        String[] hrs  = {"12","1","2","3","4","5","6","7","8","9","10","11"};
        String[] mins = {"00","05","10","15","20","25","30","35","40","45","50","55"};

        LinearLayout ll = new LinearLayout(this);
        ll.setOrientation(LinearLayout.VERTICAL);
        ll.setPadding(px(24),px(20),px(24),px(10));

        String lbl = isIn ? "CHECK IN Time" : "CHECK OUT Time";
        int lblColor = isIn ? 0xFF2E7D32 : 0xFFC62828;
        ll.addView(tv(lbl, 16, lblColor, true));
        ll.addView(gap(14));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);

        NumberPicker npH = new NumberPicker(this);
        npH.setMinValue(0); npH.setMaxValue(11);
        npH.setDisplayedValues(hrs);
        npH.setValue(isIn ? h12idx(inH) : h12idx(outH));

        TextView col = tv(":", 26, 0xFF333333, true);
        col.setPadding(px(10),0,px(10),0);

        NumberPicker npM = new NumberPicker(this);
        npM.setMinValue(0); npM.setMaxValue(11);
        npM.setDisplayedValues(mins);
        npM.setValue(isIn ? inM/5 : outM/5);

        NumberPicker npAP = new NumberPicker(this);
        npAP.setMinValue(0); npAP.setMaxValue(1);
        npAP.setDisplayedValues(new String[]{"AM","PM"});
        npAP.setValue(isIn ? (inPm?1:0) : (outPm?1:0));
        LinearLayout.LayoutParams apLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        apLp.setMarginStart(px(16));
        npAP.setLayoutParams(apLp);

        row.addView(npH); row.addView(col); row.addView(npM); row.addView(npAP);
        ll.addView(row);

        new AlertDialog.Builder(this)
            .setView(ll)
            .setPositiveButton("Set", (d,w) -> {
                int h = Integer.parseInt(hrs[npH.getValue()]);
                int m = Integer.parseInt(mins[npM.getValue()]);
                boolean pm = npAP.getValue() == 1;
                if (isIn) { inH=h; inM=m; inPm=pm; } else { outH=h; outM=m; outPm=pm; }
                saveTimePrefs();
                refreshTimeBtns(btnIn, btnOut);
                if (prefs.getBoolean("alarmEnabled",false)) {
                    ScheduleHelper.scheduleAlarms(this);
                    refreshUI();
                }
            })
            .setNegativeButton("Cancel", null).show();
    }

    int h12idx(int h24) {
        int h12 = h24 % 12;
        return h12; // 0→12, 1→1, etc.
    }

    void refreshTimeBtns(Button bIn, Button bOut) {
        if (bIn  != null) bIn.setText(fmt(inH, inM, inPm));
        if (bOut != null) bOut.setText(fmt(outH, outM, outPm));
    }

    String fmt(int h, int m, boolean pm) {
        return String.format("%d:%02d %s", h==0?12:h, m, pm?"PM":"AM");
    }

    // ── Alarm toggle ─────────────────────────────────────────────
    void toggleAlarm(boolean on) {
        if (on) {
            if (!hasMacro("checkin") || !hasMacro("checkout")) {
                new AlertDialog.Builder(this)
                    .setTitle("Macro Required")
                    .setMessage("Please record both CHECK IN and CHECK OUT macros first.")
                    .setPositiveButton("OK", null).show();
                swAlarm.setChecked(false); return;
            }
            saveTimePrefs();
            savePrefs();
            ScheduleHelper.scheduleAlarms(this);
            prefs.edit().putBoolean("alarmEnabled",true).apply();
            toast("Auto attendance ON ✓");
        } else {
            ScheduleHelper.cancelAlarms(this);
            prefs.edit().putBoolean("alarmEnabled",false).apply();
            toast("Auto attendance OFF");
        }
        refreshUI();
    }

    // ── Record / Run ──────────────────────────────────────────────
    void confirmRecord(String mode) {
        String lbl = mode.equals("checkin") ? "CHECK IN" : "CHECK OUT";
        new AlertDialog.Builder(this)
            .setTitle("Record " + lbl + " Macro")
            .setMessage("Website will open.\n\nSteps:\n1. Enter email & password\n2. Select Staff role\n3. Login\n4. Allow location\n5. Press " + lbl + "\n\nThen press ✓ DONE at top.")
            .setPositiveButton("Start", (d,w) -> {
                savePrefs();
                Intent i = new Intent(this, RecordActivity.class);
                i.putExtra("mode", mode);
                startActivityForResult(i, mode.equals("checkin")?101:102);
            })
            .setNegativeButton("Cancel", null).show();
    }

    void runNow(String mode) {
        savePrefs();
        Intent si = new Intent(this, AttendanceService.class);
        si.putExtra("mode", mode);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(si);
        else startService(si);
    }

    boolean hasMacro(String mode) {
        return !prefs.getString(mode.equals("checkin")?"macro_checkin":"macro_checkout","").isEmpty();
    }

    // ── Save / Load ───────────────────────────────────────────────
    void saveAndToast() {
        savePrefs(); saveTimePrefs();
        if (prefs.getBoolean("alarmEnabled",false)) ScheduleHelper.scheduleAlarms(this);
        refreshUI();
        toast("Settings saved ✓");
    }

    void savePrefs() {
        prefs.edit()
            .putString("url",     etUrl.getText().toString().trim())
            .putString("email",   etEmail.getText().toString().trim())
            .putString("password",etPassword.getText().toString())
            .apply();
    }

    void saveTimePrefs() {
        prefs.edit()
            .putInt("inHour",inH).putInt("inMin",inM).putBoolean("inPm",inPm)
            .putInt("outHour",outH).putInt("outMin",outM).putBoolean("outPm",outPm)
            .apply();
    }

    void loadPrefs() {
        etUrl.setText(prefs.getString("url","https://lms.gims.tech/"));
        etEmail.setText(prefs.getString("email",""));
        etPassword.setText(prefs.getString("password",""));
        inH  = prefs.getInt("inHour",8);  inM  = prefs.getInt("inMin",30);  inPm  = prefs.getBoolean("inPm",false);
        outH = prefs.getInt("outHour",5); outM = prefs.getInt("outMin",0);  outPm = prefs.getBoolean("outPm",true);
        String bName = prefs.getString("browserName","");
        if (!bName.isEmpty()) { tvBrowserName.setText("✓  "+bName); tvBrowserName.setTextColor(0xFF1B5E20); }
        boolean alarm = prefs.getBoolean("alarmEnabled",false);
        swAlarm.setChecked(alarm);
    }

    void refreshUI() {
        boolean alarm  = prefs.getBoolean("alarmEnabled",false);
        boolean hasIn  = hasMacro("checkin");
        boolean hasOut = hasMacro("checkout");

        tvStatus.setText(alarm ? "● AUTO ON" : "● AUTO OFF");
        tvStatus.setTextColor(alarm ? 0xFF69F0AE : 0xFF80CBC4);
        tvNextIn.setText("IN: " + fmt(inH,inM,inPm));
        tvNextOut.setText("OUT: " + fmt(outH,outM,outPm));
        tvLast.setText("Last: " + prefs.getString("lastAttendance","None"));

        if (tvMacroIn  != null) { tvMacroIn.setText(hasIn  ?"✅ Macro saved":"⚠ Not recorded yet");  tvMacroIn.setTextColor(hasIn  ?0xFF2E7D32:0xFFE65100); }
        if (tvMacroOut != null) { tvMacroOut.setText(hasOut?"✅ Macro saved":"⚠ Not recorded yet"); tvMacroOut.setTextColor(hasOut?0xFF2E7D32:0xFFE65100); }

        loadHistory();
    }

    void loadHistory() {
        if (llHistory==null) return;
        llHistory.removeAllViews();
        String h = prefs.getString("history","");
        if (h.isEmpty()) { llHistory.addView(tv("No records yet",12,0xFF999999,false)); return; }
        String[] arr = h.split("\\|");
        for (int i=arr.length-1; i>=Math.max(0,arr.length-8); i--) {
            boolean isIn = arr[i].contains("Check In");
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0,px(8),0,px(8));
            TextView dot = tv(isIn?"●":"●",14,isIn?0xFF2E7D32:0xFFC62828,true);
            dot.setPadding(0,0,px(8),0);
            row.addView(dot);
            row.addView(tv(arr[i],12,0xFF333333,false));
            llHistory.addView(row);
            llHistory.addView(div());
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req,res,data);
        refreshUI();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadPrefs(); refreshUI();
    }

    // ── Permissions ───────────────────────────────────────────────
    void askPerms() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
            ActivityCompat.requestPermissions(this,new String[]{android.Manifest.permission.POST_NOTIFICATIONS,android.Manifest.permission.ACCESS_FINE_LOCATION},1);
        else
            ActivityCompat.requestPermissions(this,new String[]{android.Manifest.permission.ACCESS_FINE_LOCATION},1);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
            if (!am.canScheduleExactAlarms()) {
                new AlertDialog.Builder(this)
                    .setTitle("Exact Alarm Permission")
                    .setMessage("Allow exact alarms so bot runs on time.")
                    .setPositiveButton("Allow", (d,w)->{
                        startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:"+getPackageName())));
                    })
                    .setNegativeButton("Later",null).show();
            }
        }
    }

    void checkBattery() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
            if (pm!=null && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
                new AlertDialog.Builder(this)
                    .setTitle("Battery Optimization")
                    .setMessage("Exclude from battery optimization so bot works reliably.")
                    .setPositiveButton("Settings",(d,w)->{
                        Intent i=new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,Uri.parse("package:"+getPackageName()));
                        startActivity(i);
                    })
                    .setNegativeButton("Later",null).show();
            }
        }
    }

    // ── UI helpers ────────────────────────────────────────────────
    int px(int dp) { return Math.round(dp * getResources().getDisplayMetrics().density); }

    TextView tv(String t, int sp, int color, boolean bold) {
        TextView v = new TextView(this); v.setText(t); v.setTextSize(sp); v.setTextColor(color);
        if (bold) v.setTypeface(null,android.graphics.Typeface.BOLD); return v;
    }

    EditText field(String hint, boolean pass) {
        EditText et = new EditText(this); et.setHint(hint); et.setTextSize(14);
        et.setTextColor(0xFF222222); et.setHintTextColor(0xFFAAAAAA);
        et.setBackground(null);
        if (pass) et.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        return et;
    }

    LinearLayout fieldRow(String icon, EditText et) {
        LinearLayout r = new LinearLayout(this); r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL); r.setLayoutParams(fw());
        TextView ic = tv(icon,18,0xFF1B5E20,false); ic.setPadding(0,0,px(10),0);
        et.setLayoutParams(wt(1f));
        r.addView(ic); r.addView(et); return r;
    }

    LinearLayout card() {
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL);
        c.setBackgroundColor(0xFFFFFFFF); c.setPadding(px(16),px(14),px(16),px(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(fw());
        lp.setMargins(0,0,0,px(10)); c.setLayoutParams(lp);
        // rounded shadow via outline
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) c.setElevation(px(2));
        return c;
    }

    LinearLayout pill(int color) {
        LinearLayout p = new LinearLayout(this); p.setOrientation(LinearLayout.VERTICAL);
        p.setBackgroundColor(color); p.setPadding(px(10),px(8),px(10),px(8)); return p;
    }

    TextView secHead(String t) {
        TextView tv = tv(t,11,0xFF2E7D32,true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(fw());
        lp.setMargins(0,px(4),0,px(4)); tv.setLayoutParams(lp);
        tv.setAllCaps(true); tv.setLetterSpacing(0.1f); return tv;
    }

    TextView note(String t) {
        TextView tv = tv(t,10,0xFF888888,false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(fw());
        lp.topMargin=px(4); tv.setLayoutParams(lp); return tv;
    }

    Button actionBtn(String text, int color) {
        Button b = new Button(this); b.setText(text); b.setTextColor(0xFFFFFFFF);
        b.setBackgroundColor(color); b.setTextSize(11);
        b.setPadding(px(10),px(4),px(10),px(4)); return b;
    }

    Button bigColorBtn(String text, int color) {
        Button b = new Button(this); b.setText(text); b.setTextColor(0xFFFFFFFF);
        b.setBackgroundColor(color); b.setTextSize(15);
        b.setTypeface(null,android.graphics.Typeface.BOLD);
        b.setPadding(0,px(6),0,px(6)); return b;
    }

    android.graphics.drawable.Drawable circle(int color) {
        android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
        gd.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        gd.setColor(color); return gd;
    }

    View div() {
        View v = new View(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(fw());
        lp.setMargins(0,px(6),0,px(6)); v.setLayoutParams(lp);
        v.setBackgroundColor(0xFFEEEEEE); v.getLayoutParams().height=1; return v;
    }

    View gap(int dp) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(fw().width, px(dp))); return v;
    }

    LinearLayout.LayoutParams fw() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    LinearLayout.LayoutParams wt(float w) {
        return new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, w);
    }

    void toast(String msg) { Toast.makeText(this,msg,Toast.LENGTH_SHORT).show(); }
}

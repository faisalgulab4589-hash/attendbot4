package com.attendbot;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.os.*;
import android.util.Log;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import android.graphics.Color;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.*;

public class AttendanceWebActivity extends Activity {

    static final String TAG = "AttendWebAct";
    WebView webView;
    Handler handler;
    SharedPreferences prefs;
    String mode;
    boolean hasMacro;
    boolean taskDone = false;
    boolean loginDone = false;
    JSONArray macroEvents;
    int macroIndex = 0;
    TextView tvStatus;
    ProgressBar progress;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs    = getSharedPreferences("AttendBot", MODE_PRIVATE);
        handler  = new Handler(Looper.getMainLooper());
        mode     = getIntent().getStringExtra("mode");
        hasMacro = getIntent().getBooleanExtra("hasMacro", false);
        if (mode == null) mode = "checkin";

        if (hasMacro) {
            String key = mode.equals("checkin") ? "macro_checkin" : "macro_checkout";
            try { macroEvents = new JSONArray(prefs.getString(key, "[]")); }
            catch (Exception e) { macroEvents = new JSONArray(); hasMacro = false; }
        }
        buildUI();
    }

    void buildUI() {
        // Root
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);

        // Top bar
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.VERTICAL);
        topBar.setBackgroundColor(mode.equals("checkin") ? 0xFF1B5E20 : 0xFFB71C1C);
        topBar.setPadding(dp(16), dp(36), dp(16), dp(10));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.setLayoutParams(fw());

        String modeLabel = mode.equals("checkin") ? "✅  CHECK IN" : "🚪  CHECK OUT";
        String subLabel  = hasMacro ? "Replaying macro..." : "Auto login...";
        TextView tvTitle = makeTv(modeLabel, 16, Color.WHITE, true);
        tvTitle.setLayoutParams(wt(1f));
        Button btnClose = new Button(this);
        btnClose.setText("✕");
        btnClose.setTextColor(Color.WHITE);
        btnClose.setBackgroundColor(Color.TRANSPARENT);
        btnClose.setOnClickListener(v -> confirmClose());
        titleRow.addView(tvTitle);
        titleRow.addView(btnClose);

        tvStatus = makeTv(subLabel, 11, 0xFFB2DFDB, false);
        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(fw());
        pbLp.topMargin = dp(6);
        progress.setLayoutParams(pbLp);

        topBar.addView(titleRow);
        topBar.addView(tvStatus);
        topBar.addView(progress);

        // WebView — uses selected browser's user agent but renders INSIDE app
        webView = new WebView(this);
        LinearLayout.LayoutParams wvLp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        webView.setLayoutParams(wvLp);

        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setDatabaseEnabled(true);
        ws.setGeolocationEnabled(true);
        ws.setSupportZoom(true);
        ws.setBuiltInZoomControls(true);
        ws.setDisplayZoomControls(false);
        ws.setLoadWithOverviewMode(true);
        ws.setUseWideViewPort(true);
        ws.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        // Use selected browser's UA or Chrome mobile
        String browserPkg = prefs.getString("browserPkg", "");
        ws.setUserAgentString(
            "Mozilla/5.0 (Linux; Android 11; Mobile) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36");

        webView.setWebViewClient(new WebViewClient() {
            int loadCount = 0;
            @Override
            public void onPageFinished(WebView v, String url) {
                if (taskDone) return;
                Log.d(TAG, "Page loaded #" + loadCount + ": " + url);
                loadCount++;
                // Allow location on every page
                allowLocation(v);
                if (loadCount == 1) {
                    // First load: login page
                    handler.postDelayed(() -> {
                        if (hasMacro && macroEvents.length() > 0) {
                            macroIndex = 0;
                            replayNext();
                        } else {
                            autoLogin();
                        }
                    }, 2000);
                } else {
                    // After login redirect: click attendance button
                    handler.postDelayed(() -> clickAttendanceBtn(v), 2500);
                }
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onGeolocationPermissionsShowPrompt(String origin,
                GeolocationPermissions.Callback cb) {
                Log.d(TAG, "Location → ALLOW: " + origin);
                cb.invoke(origin, true, false); // Always allow
            }
        });

        root.addView(topBar);
        root.addView(webView);
        setContentView(root);

        String url = prefs.getString("url", "https://lms.gims.tech/");
        setStatus("Loading " + url + "...");
        webView.loadUrl(url);
    }

    void allowLocation(WebView v) {
        v.evaluateJavascript(
            "if(navigator.geolocation){navigator.geolocation.getCurrentPosition" +
            "(function(){},function(){},{enableHighAccuracy:true});}",null);
    }

    // ── AUTO LOGIN ──────────────────────────────────────────────────────────
    void autoLogin() {
        setStatus("Filling login form...");
        String email = esc(prefs.getString("email",""));
        String pass  = esc(prefs.getString("password",""));

        String js =
            "(function(){" +
            // Find email
            "  var ef=document.querySelector('input[type=email],input[name*=email i],input[id*=email i],input[placeholder*=email i]');" +
            "  if(!ef){var ins=document.querySelectorAll('input[type=text],input:not([type])');for(var i=0;i<ins.length;i++){var p=(ins[i].placeholder||'').toLowerCase();if(p.includes('email')||p.includes('user')){ef=ins[i];break;}}}" +
            // Find password
            "  var pf=document.querySelector('input[type=password]');" +
            // Find role select
            "  var rs=document.querySelector('select');" +
            "  function fill(el,val){if(!el)return;el.focus();var s=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value');if(s)s.set.call(el,val);else el.value=val;el.dispatchEvent(new Event('input',{bubbles:true}));el.dispatchEvent(new Event('change',{bubbles:true}));}" +
            "  fill(ef,'"+email+"');" +
            "  fill(pf,'"+pass+"');" +
            "  if(rs){for(var j=0;j<rs.options.length;j++){if((rs.options[j].text+rs.options[j].value).toLowerCase().includes('staff')){rs.selectedIndex=j;rs.dispatchEvent(new Event('change',{bubbles:true}));break;}}}" +
            "  return JSON.stringify({email:!!ef,pass:!!pf,role:!!rs});" +
            "})()";

        webView.evaluateJavascript(js, r -> {
            Log.d(TAG,"fill:"+r);
            setStatus("Clicking Login...");
            handler.postDelayed(this::clickLogin, 1000);
        });
    }

    void clickLogin() {
        String js =
            "(function(){" +
            "  var btns=document.querySelectorAll('button,input[type=submit],[role=button],.btn');" +
            "  for(var i=0;i<btns.length;i++){var t=(btns[i].textContent||btns[i].value||'').toLowerCase();if(t.includes('login')||t.includes('sign in')||t.includes('submit')){btns[i].click();return 'ok:'+t;}}" +
            "  var f=document.querySelector('form');if(f){f.submit();return 'form';}" +
            "  return 'not-found';" +
            "})()";
        webView.evaluateJavascript(js, r -> {
            Log.d(TAG,"loginBtn:"+r);
            setStatus("Logging in...");
        });
    }

    // ── ATTENDANCE BUTTON ───────────────────────────────────────────────────
    void clickAttendanceBtn(WebView v) {
        if (taskDone) return;
        String kw  = mode.equals("checkin") ? "check in"  : "check out";
        String kw2 = mode.equals("checkin") ? "checkin"   : "checkout";
        String kw3 = mode.equals("checkin") ? "check-in"  : "check-out";
        String kw4 = mode.equals("checkin") ? "in"        : "out";
        setStatus("Looking for " + (mode.equals("checkin")?"CHECK IN":"CHECK OUT") + " button...");

        String js =
            "(function(){" +
            "  var all=document.querySelectorAll('button,a,input[type=button],[role=button],[class*=check],[id*=check]');" +
            "  for(var i=0;i<all.length;i++){" +
            "    var t=(all[i].textContent||all[i].value||all[i].innerText||'').replace(/\\s+/g,' ').trim().toLowerCase();" +
            "    if(t==='"+kw+"'||t==='"+kw2+"'||t==='"+kw3+"'||t.includes('"+kw+"')||t.includes('"+kw2+"')){" +
            "      all[i].scrollIntoView({block:'center'});all[i].click();return 'clicked:'+all[i].textContent.trim();" +
            "    }" +
            "  }" +
            "  return 'not-found';" +
            "})()";

        v.evaluateJavascript(js, r -> {
            Log.d(TAG,"attendBtn:"+r);
            if (r!=null && r.contains("clicked")) {
                taskDone = true;
                recordSuccess();
            } else {
                handler.postDelayed(() -> retryAttendBtn(), 3000);
            }
        });
    }

    void retryAttendBtn() {
        if (taskDone) return;
        String kw = mode.equals("checkin") ? "check in" : "check out";
        String js =
            "(function(){" +
            "  var all=document.querySelectorAll('*');" +
            "  for(var i=0;i<all.length;i++){" +
            "    var tag=all[i].tagName.toLowerCase();" +
            "    if(tag!=='button'&&tag!=='a'&&!all[i].onclick)continue;" +
            "    var t=(all[i].textContent||'').trim().toLowerCase();" +
            "    if(t.includes('"+kw+"')){all[i].click();return 'retry:'+t;}" +
            "  }" +
            "  return 'not-found:'+document.title;" +
            "})()";
        webView.evaluateJavascript(js, r -> {
            Log.d(TAG,"retry:"+r);
            if (r!=null && r.contains("retry")) {
                taskDone = true;
                recordSuccess();
            } else {
                runOnUiThread(() -> setStatus("Button not found. Please tap it manually."));
            }
        });
    }

    // ── MACRO REPLAY ────────────────────────────────────────────────────────
    void replayNext() {
        if (taskDone || macroIndex >= macroEvents.length()) {
            recordSuccess(); return;
        }
        try {
            JSONObject ev = macroEvents.getJSONObject(macroIndex);
            String type = ev.optString("type","");
            String sel  = ev.optString("selector","");
            String xpath= ev.optString("xpath","");
            String val  = ev.optString("value","");
            String text = ev.optString("text","");
            String opt  = ev.optString("optionText","");

            if (val.equals("__PASSWORD__"))           val = prefs.getString("password","");
            if (val.contains("@") || val.equals(prefs.getString("email",""))) val = prefs.getString("email","");

            setStatus("Step "+(macroIndex+1)+"/"+macroEvents.length()+": "+type);
            String js = stepJS(type, sel, xpath, val, text, opt);
            final int idx = macroIndex;
            webView.evaluateJavascript(js, r -> {
                Log.d(TAG,"macro["+idx+"]:"+r);
                macroIndex++;
                handler.postDelayed(this::replayNext, type.equals("click")?1200:500);
            });
        } catch(Exception e) {
            macroIndex++;
            handler.postDelayed(this::replayNext, 400);
        }
    }

    String stepJS(String type, String sel, String xpath, String val, String text, String opt) {
        String es=esc(sel), ex=esc(xpath), ev=esc(val), et=esc(text), eo=esc(opt);
        String finder = "(function fnd(){var el=null;try{el=document.querySelector('"+es+"');}catch(e){}if(el)return el;try{var xr=document.evaluate('"+ex+"',document,null,XPathResult.FIRST_ORDERED_NODE_TYPE,null);if(xr.singleNodeValue)return xr.singleNodeValue;}catch(e){}if('"+et+"'){var a=document.querySelectorAll('button,a,[role=button]');for(var i=0;i<a.length;i++){if((a[i].textContent||'').trim().toLowerCase().includes('"+et.toLowerCase()+"'))return a[i];}}return null;})()";
        switch(type) {
            case "click":
                return "(function(){var el="+finder+";if(!el)return 'nf';el.scrollIntoView({block:'center'});el.click();return 'ok';})()";
            case "type": case "input":
                return "(function(){var el="+finder+";if(!el)return 'nf';el.focus();var s=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value');if(s)s.set.call(el,'"+ev+"');else el.value='"+ev+"';el.dispatchEvent(new Event('input',{bubbles:true}));el.dispatchEvent(new Event('change',{bubbles:true}));return 'ok';})()";
            case "select":
                return "(function(){var el="+finder+";if(!el)return 'nf';for(var i=0;i<el.options.length;i++){if(el.options[i].value==='"+ev+"'||el.options[i].text.toLowerCase().includes('"+eo.toLowerCase()+"')){el.selectedIndex=i;el.dispatchEvent(new Event('change',{bubbles:true}));return 'ok:'+el.options[i].text;}}return 'nf-opt';})()";
            default: return "'skip:"+type+"'";
        }
    }

    // ── SUCCESS ─────────────────────────────────────────────────────────────
    void recordSuccess() {
        String now   = new SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(new Date());
        String label = mode.equals("checkin") ? "Check In" : "Check Out";
        prefs.edit().putString("lastAttendance", now+" ("+label+")").apply();
        String h = prefs.getString("history","");
        h += (h.isEmpty()?"":"|") + now+" ("+label+")";
        prefs.edit().putString("history", h).apply();

        runOnUiThread(() -> {
            progress.setIndeterminate(false);
            progress.setMax(1); progress.setProgress(1);
            setStatus((mode.equals("checkin")?"CHECK IN ✅":"CHECK OUT 🚪") + " Done! " + now);
            handler.postDelayed(() ->
                new AlertDialog.Builder(this)
                    .setTitle((mode.equals("checkin")?"CHECK IN ✅":"CHECK OUT 🚪") + " Complete!")
                    .setMessage("Time: " + now + "\n\nAttendance recorded successfully!")
                    .setPositiveButton("OK", (d,w) -> finish())
                    .setCancelable(false).show()
            , 800);
        });
    }

    void confirmClose() {
        if (taskDone) { finish(); return; }
        new AlertDialog.Builder(this)
            .setTitle("Close?")
            .setMessage("Attendance not done yet. Close anyway?")
            .setPositiveButton("Yes",(d,w)->finish())
            .setNegativeButton("No",null).show();
    }

    void setStatus(String s) { runOnUiThread(() -> tvStatus.setText(s)); }

    String esc(String s) {
        if (s==null) return "";
        return s.replace("\\","\\\\").replace("'","\\'").replace("\n","\\n").replace("\r","");
    }

    TextView makeTv(String t,int sp,int c,boolean bold) {
        TextView v=new TextView(this);v.setText(t);v.setTextSize(sp);v.setTextColor(c);
        if(bold)v.setTypeface(null,android.graphics.Typeface.BOLD);return v;
    }
    int dp(int d){return Math.round(d*getResources().getDisplayMetrics().density);}
    LinearLayout.LayoutParams fw(){return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT);}
    LinearLayout.LayoutParams wt(float w){return new LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.WRAP_CONTENT,w);}

    @Override public void onBackPressed() { confirmClose(); }
    @Override protected void onDestroy() { super.onDestroy(); if(webView!=null){webView.destroy();webView=null;} }
}

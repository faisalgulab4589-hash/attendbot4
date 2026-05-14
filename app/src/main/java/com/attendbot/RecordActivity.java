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

public class RecordActivity extends Activity {

    static final String TAG = "RecordActivity";
    WebView webView;
    Handler handler;
    SharedPreferences prefs;
    String recordMode;
    TextView tvStatus;
    boolean recording = false;

    static final String RECORDER_JS =
        "if(!window.__ab_rec){window.__ab_rec=true;window.__ab_evts=[];window.__ab_t=Date.now();" +
        "function getsel(el){if(!el||el===document.body)return'body';if(el.id)return'#'+el.id;" +
        "var cls=Array.from(el.classList||[]).join('.');var tag=el.tagName.toLowerCase();" +
        "if(cls)return tag+'.'+cls;if(el.name)return tag+'[name=\"'+el.name+'\"]';" +
        "if(el.placeholder)return tag+'[placeholder*=\"'+el.placeholder.substring(0,15)+'\"]';return tag;}" +
        "function getxp(el){if(el.id)return'//*[@id=\"'+el.id+'\"]';if(el===document.body)return'/html/body';" +
        "var idx=0,s=el.previousSibling;while(s){if(s.nodeType===1&&s.tagName===el.tagName)idx++;s=s.previousSibling;}" +
        "return getxp(el.parentNode)+'/'+el.tagName.toLowerCase()+'['+(idx+1)+']';}" +
        "function rec(type,el,extra){var e={type:type,ts:Date.now()-window.__ab_t,selector:getsel(el)," +
        "xpath:getxp(el),tag:(el.tagName||'').toLowerCase(),text:(el.textContent||el.value||'').trim().substring(0,80)," +
        "value:(el.value||''),url:window.location.href};if(extra)Object.assign(e,extra);window.__ab_evts.push(e);}" +
        "document.addEventListener('click',function(e){rec('click',e.target,{x:e.clientX,y:e.clientY});},true);" +
        "document.addEventListener('change',function(e){var el=e.target;" +
        "if(el.tagName==='SELECT'){var o=el.options[el.selectedIndex];rec('select',el,{value:el.value,optionText:o?o.text:''});}" +
        "else if(el.type==='password'){rec('input',el,{value:'__PASSWORD__',inputType:el.type});}" +
        "else{rec('input',el,{value:el.value,inputType:el.type});}},true);}";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("AttendBot", MODE_PRIVATE);
        handler = new Handler(Looper.getMainLooper());
        recordMode = getIntent().getStringExtra("mode");
        if (recordMode == null) recordMode = "checkin";
        buildUI();
    }

    void buildUI() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.VERTICAL);
        topBar.setBackgroundColor(0xFFB71C1C);
        topBar.setPadding(dp(16), dp(36), dp(16), dp(10));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        String label = recordMode.equals("checkin") ? "CHECK IN" : "CHECK OUT";
        TextView tvTitle = makeTv("⏺  Recording: " + label, 15, Color.WHITE, true);
        tvTitle.setLayoutParams(wt(1f));

        Button btnDone = new Button(this);
        btnDone.setText("✓ DONE");
        btnDone.setTextColor(0xFF1B5E20);
        btnDone.setBackgroundColor(Color.WHITE);
        btnDone.setPadding(dp(12), dp(4), dp(12), dp(4));

        Button btnCancel = new Button(this);
        btnCancel.setText("✕");
        btnCancel.setTextColor(0xFFFFCCCC);
        btnCancel.setBackgroundColor(Color.TRANSPARENT);

        titleRow.addView(tvTitle);
        titleRow.addView(btnDone);
        titleRow.addView(btnCancel);

        tvStatus = makeTv("Login → tap " + label + " → press DONE", 11, 0xFFFFCCCC, false);

        topBar.addView(titleRow);
        topBar.addView(tvStatus);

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
        ws.setUserAgentString(
            "Mozilla/5.0 (Linux; Android 11; Mobile) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView v, String url) {
                v.evaluateJavascript(RECORDER_JS, null);
                tvStatus.setText("Recording... Login → " + (recordMode.equals("checkin")?"CHECK IN":"CHECK OUT") + " → DONE");
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback cb) {
                cb.invoke(origin, true, false);
            }
        });

        root.addView(topBar);
        root.addView(webView);
        setContentView(root);

        String url = prefs.getString("url", "https://lms.gims.tech/");
        webView.loadUrl(url);
        recording = true;

        btnDone.setOnClickListener(v -> finishRecording(btnDone));
        btnCancel.setOnClickListener(v -> new AlertDialog.Builder(this)
            .setTitle("Cancel Recording?")
            .setMessage("Recording will NOT be saved.")
            .setPositiveButton("Yes", (d,w) -> finish())
            .setNegativeButton("No", null).show());
    }

    void finishRecording(Button btnDone) {
        tvStatus.setText("Saving...");
        btnDone.setEnabled(false);
        webView.evaluateJavascript(
            "(function(){return JSON.stringify(window.__ab_evts||[]);})();",
            evJson -> handler.post(() -> {
                try {
                    String clean = evJson;
                    if (clean.startsWith("\"") && clean.endsWith("\"")) {
                        clean = clean.substring(1, clean.length()-1)
                            .replace("\\\"","\"").replace("\\\\","\\").replace("\\n","\n");
                    }
                    JSONArray arr = new JSONArray(clean);
                    // Filter: dedupe consecutive type events
                    java.util.LinkedHashMap<String,JSONObject> lastType = new java.util.LinkedHashMap<>();
                    JSONArray filtered = new JSONArray();
                    for (int i=0;i<arr.length();i++) {
                        JSONObject ev = arr.getJSONObject(i);
                        String t = ev.optString("type","");
                        if (t.equals("type")) { lastType.put(ev.optString("selector",""),ev); }
                        else { for(JSONObject te:lastType.values())filtered.put(te); lastType.clear(); filtered.put(ev); }
                    }
                    for(JSONObject te:lastType.values())filtered.put(te);

                    if (filtered.length() == 0) {
                        Toast.makeText(this,"No actions recorded. Try again.",Toast.LENGTH_LONG).show();
                        btnDone.setEnabled(true); return;
                    }
                    String key = recordMode.equals("checkin")?"macro_checkin":"macro_checkout";
                    prefs.edit().putString(key, filtered.toString()).apply();
                    String lbl = recordMode.equals("checkin")?"CHECK IN":"CHECK OUT";
                    new AlertDialog.Builder(this)
                        .setTitle("✅  Saved!")
                        .setMessage(lbl + " macro saved.\n" + filtered.length() + " steps recorded.\n\nBot will replay these automatically.")
                        .setPositiveButton("OK", (d,w) -> finish())
                        .setCancelable(false).show();
                } catch(Exception e) {
                    Log.e(TAG,"Save error:"+e.getMessage());
                    Toast.makeText(this,"Error saving. Try again.",Toast.LENGTH_SHORT).show();
                    btnDone.setEnabled(true);
                }
            })
        );
    }

    @Override
    public void onBackPressed() {
        if (webView.canGoBack()) webView.goBack();
        else new AlertDialog.Builder(this)
            .setTitle("Stop Recording?")
            .setPositiveButton("Yes",(d,w)->finish())
            .setNegativeButton("No",null).show();
    }

    TextView makeTv(String t,int sp,int c,boolean bold){
        TextView v=new TextView(this);v.setText(t);v.setTextSize(sp);v.setTextColor(c);
        if(bold)v.setTypeface(null,android.graphics.Typeface.BOLD);return v;}
    int dp(int d){return Math.round(d*getResources().getDisplayMetrics().density);}
    LinearLayout.LayoutParams wt(float w){return new LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.WRAP_CONTENT,w);}

    @Override protected void onDestroy(){super.onDestroy();if(webView!=null){webView.destroy();webView=null;}}
}

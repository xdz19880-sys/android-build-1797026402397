package com.titanai.offline;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.BroadcastReceiver;
import android.content.IntentFilter;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.DialogInterface;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.media.AudioManager;
import android.hardware.camera2.CameraManager;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int PICK_FILE=42, PICK_EXPORT=43, PICK_KNOWLEDGE=44;
    private final ArrayList<String> recentTurns=new ArrayList<>();
    private String attachedContext="";
    private final int bg=Color.rgb(8,10,18), panel=Color.rgb(20,24,38), accent=Color.rgb(124,92,246), muted=Color.rgb(160,170,190);
    private LinearLayout messages; private EditText input; private TextView status,modelName; private ScrollView scroll; private Button sendButton; private boolean generating=false;
    private final ExecutorService aiExecutor=Executors.newSingleThreadExecutor();
    private android.content.SharedPreferences prefs; private File knowledgeDir;
    private int maxTokens=512; private String speedProfile="سحابي"; private boolean codingMode=false; private TextView lastAssistantMessage; private boolean cloudMode=true; private String cloudModel="openai/gpt-oss-20b"; private String provider="groq"; private String geminiModel="gemini-3.5-flash-lite"; private TextView modeLabel; private boolean missionMode=false, autoPilot=false, selfCheck=true, godMode=true; private String brainMemory=""; private boolean monsterSequenceRunning=false; private int monsterSequenceId=0;
    private BroadcastReceiver termuxResultReceiver; private int termuxExecutionId=1000; private final ArrayDeque<String> termuxCommandQueue=new ArrayDeque<>(); private boolean termuxQueueRunning=false; private int termuxQueueTotal=0;

    @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);prefs=getSharedPreferences("titan",MODE_PRIVATE);File base=getExternalFilesDir(null);if(base==null)base=getFilesDir();knowledgeDir=new File(base,"knowledge");if(!knowledgeDir.exists())knowledgeDir.mkdirs();missionMode=prefs.getBoolean("mission_mode",false);godMode=prefs.getBoolean("god_mode",true);autoPilot=prefs.getBoolean("auto_pilot",false);selfCheck=prefs.getBoolean("self_check",true);brainMemory=prefs.getString("brain_memory","");maxTokens=prefs.getInt("max_tokens",512);speedProfile="سحابي";codingMode=prefs.getBoolean("coding_mode",false);cloudModel=prefs.getString("cloud_model","openai/gpt-oss-20b");cloudMode=prefs.getBoolean("cloud_mode",false);provider=prefs.getString("provider","groq");if(!provider.equals("groq")&&!provider.equals("gemini"))provider="groq";geminiModel=prefs.getString("gemini_model","gemini-3.5-flash-lite");cloudMode=true;buildUi();restoreChat();refreshStatus();}
    @Override protected void onResume(){
        super.onResume();
        if(termuxResultReceiver==null){
            termuxResultReceiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){
                appendTermuxResultToChat(i.getStringExtra("output"),i.getIntExtra("exit",-1),i.getLongExtra("time",System.currentTimeMillis()));
            }};
            IntentFilter f=new IntentFilter(TermuxResultService.ACTION_RESULT);
            if(Build.VERSION.SDK_INT>=33)registerReceiver(termuxResultReceiver,f,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(termuxResultReceiver,f);
        }
        long resultTime=prefs.getLong("termux_last_time",0L);
        if(resultTime>prefs.getLong("termux_last_shown_time",0L)){
            appendTermuxResultToChat(prefs.getString("termux_last_output",""),prefs.getInt("termux_last_exit",-1),resultTime);
        }
    }
    private void appendTermuxResultToChat(String output,int exit,long resultTime){
        if(resultTime<=prefs.getLong("termux_last_shown_time",0L))return;
        String safeOutput=output==null||output.isEmpty()?"لا توجد مخرجات":output;
        String low=safeOutput.toLowerCase(Locale.ROOT);
        if(low.contains("cannot bind netlink socket")||low.contains("permission denied")&&low.contains("netlink"))safeOutput+="\n\n[تحليل TITAN] Android/Termux منع فتح Netlink لهذه العملية. لم يُحاول TITAN تجاوز الحماية. جرّب أوامر القراءة البديلة: ip addr ثم ip route ثم ifconfig. قد تبقى بعض التفاصيل غير متاحة دون صلاحيات نظام.";
        else if(low.contains("/proc/net/dev")&&low.contains("permission denied"))safeOutput+="\n\n[تحليل TITAN] قراءة هذا الملف محجوبة من Android على هذا الجهاز. استخدم ip -brief addr أو ip route أو termux-wifi-connectioninfo بدلاً منه.";
        else if(low.contains("command not found")||low.contains("not found"))safeOutput+="\n\n[تحليل TITAN] الأداة غير مثبتة أو ليست ضمن PATH. تحقق باستخدام command -v اسم_الأداة أو pkg search اسم_الحزمة.";
        String report="نتيجة Termux • "+(exit==0?"نجاح":"رمز الخروج "+exit)+"\n\n"+safeOutput;
        addTermuxHistory("[نتيجة "+(exit==0?"نجاح":"خروج "+exit)+"] "+safeOutput.substring(0,Math.min(500,safeOutput.length())).replace("\n"," "));
        addMessage(report,false);recentTurns.add("TITAN: "+report);while(recentTurns.size()>8)recentTurns.remove(0);saveChat();
        prefs.edit().putLong("termux_last_shown_time",resultTime).apply();
        if(termuxQueueRunning) runNextQueuedTermuxCommand();
    }
    @Override protected void onPause(){if(termuxResultReceiver!=null){try{unregisterReceiver(termuxResultReceiver);}catch(Exception ignored){}termuxResultReceiver=null;}super.onPause();}
    private TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(null,Typeface.BOLD);t.setGravity(Gravity.RIGHT);return t;}
    private GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);return d;}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout.LayoutParams lp(int w,int h){return new LinearLayout.LayoutParams(w,h);}
    private void buildUi(){
        LinearLayout root=column();root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);root.setBackgroundColor(bg);root.setPadding(16,10,16,12);setContentView(root);
        // Android 15 enforces edge-to-edge for targetSdk 35. Apply system-bar insets so bottom controls remain tappable.
        root.setOnApplyWindowInsetsListener((v, windowInsets) -> {
            int topInset=0, bottomInset=0;
            if(Build.VERSION.SDK_INT>=30){
                android.graphics.Insets bars=windowInsets.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
                topInset=bars.top; bottomInset=bars.bottom;
            } else {
                topInset=windowInsets.getSystemWindowInsetTop(); bottomInset=windowInsets.getSystemWindowInsetBottom();
            }
            v.setPadding(16,10+topInset,16,12+bottomInset);
            return windowInsets;
        });
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE | android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout brand=column();TextView logo=text("TITAN",25,Color.WHITE,true);logo.setGravity(Gravity.RIGHT);brand.addView(logo);
        TextView sub=text("مساعدك الذكي • الإصدار 8.3.0 AUTONOMOUS AGENT",12,muted,false);sub.setPadding(0,1,0,0);brand.addView(sub);
        header.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        Button settings=button("الإعدادات ⚙");settings.setTextSize(11);settings.setBackground(shape(0xFF24283A,24));settings.setOnClickListener(v->showApiSettings());header.addView(settings,lp(-2,42));root.addView(header);
        LinearLayout modeCard=column();modeCard.setPadding(14,12,14,12);modeCard.setBackground(shape(panel,22));
        LinearLayout modeRow=new LinearLayout(this);modeRow.setGravity(Gravity.CENTER_VERTICAL);
        modeLabel=text(provider.equals("gemini")?"Gemini Cloud • سحابي":"Groq Cloud • سحابي",14,Color.WHITE,true);modeRow.addView(modeLabel,new LinearLayout.LayoutParams(0,-2,1));
        TextView live=text("●",13,0xFF34D399,true);live.setGravity(Gravity.CENTER);modeRow.addView(live,lp(28,-2));modeCard.addView(modeRow);
        TextView modeHint=text("TITAN يعمل عبر خدمات الذكاء الاصطناعي السحابية ويتطلب اتصالاً بالإنترنت.",11,muted,false);modeHint.setPadding(0,5,0,0);modeCard.addView(modeHint);
        LinearLayout switchRow=new LinearLayout(this);switchRow.setPadding(0,12,0,0);
        Button groq=button("⚡ Groq Cloud");groq.setOnClickListener(v->{if(ApiKeyStore.get(this).isEmpty()){showGroqSettings();return;}selectProvider("groq");});
        Button gemini=button("✦ Gemini Cloud");gemini.setOnClickListener(v->{if(GeminiKeyStore.get(this).isEmpty()){showGeminiSettings();return;}selectProvider("gemini");});
        switchRow.addView(groq,new LinearLayout.LayoutParams(0,44,1));LinearLayout.LayoutParams g2=new LinearLayout.LayoutParams(0,44,1);g2.setMargins(7,0,0,0);switchRow.addView(gemini,g2);modeCard.addView(switchRow);root.addView(modeCard);
        LinearLayout card=column();card.setPadding(14,11,14,11);card.setBackground(shape(panel,20));status=text("جارٍ فحص المحرك…",13,Color.WHITE,true);card.addView(status);modelName=text("لا يوجد نموذج نشط",11,muted,false);modelName.setPadding(0,5,0,0);card.addView(modelName);root.addView(card,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout termuxBar=new LinearLayout(this);termuxBar.setPadding(0,7,0,7);termuxBar.setGravity(Gravity.CENTER_VERTICAL);
        Button termuxCenter=button("مركز Termux");termuxCenter.setTextSize(11);termuxCenter.setOnClickListener(v->showTermuxControlCenter());
        Button termuxCheck=button("فحص شامل");termuxCheck.setTextSize(11);termuxCheck.setOnClickListener(v->runTermuxHealthCheck());
        Button termuxHistory=button("السجل");termuxHistory.setTextSize(11);termuxHistory.setOnClickListener(v->showTermuxHistory());
        termuxBar.addView(termuxCenter,new LinearLayout.LayoutParams(0,42,1));LinearLayout.LayoutParams tb2=new LinearLayout.LayoutParams(0,42,1);tb2.setMargins(6,0,6,0);termuxBar.addView(termuxCheck,tb2);termuxBar.addView(termuxHistory,new LinearLayout.LayoutParams(0,42,1));root.addView(termuxBar);
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);scroll.setVerticalScrollBarEnabled(false);messages=column();messages.setPadding(2,4,2,14);scroll.addView(messages);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        TextView footer=text("TITAN AI • CHAT CONTROL • TERMUX",10,muted,false);footer.setGravity(Gravity.CENTER);footer.setPadding(0,5,0,5);root.addView(footer);

        LinearLayout composer=new LinearLayout(this);composer.setGravity(Gravity.CENTER_VERTICAL);composer.setPadding(10,7,7,7);composer.setMinimumHeight(62);composer.setBackground(shape(0xFF171A27,26));
        input=new EditText(this);input.setTextColor(Color.WHITE);input.setHintTextColor(muted);input.setHint("اكتب رسالتك إلى TITAN…");input.setTextSize(15);input.setMaxLines(4);input.setPadding(10,8,10,8);input.setBackgroundColor(Color.TRANSPARENT);input.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);composer.addView(input,new LinearLayout.LayoutParams(0,-2,1));
        sendButton=button("إرسال ↑");sendButton.setTextSize(13);sendButton.setOnClickListener(v->send());composer.addView(sendButton,lp(94,50));root.addView(composer,lp(-1,-2));
        refreshModeUi();
    }
    private void selectProvider(String next){
        provider=("gemini".equals(next)?"gemini":"groq");cloudMode=true;
        prefs.edit().putString("provider",provider).putBoolean("cloud_mode",cloudMode).apply();
        refreshModeUi();refreshStatus();
    }
    private void refreshModeUi(){
        String label=autoPilot?"TITAN AUTO PILOT • اختيار تلقائي":provider.equals("groq")?"Groq Cloud • سريع":"Gemini Cloud • ذكي";
        if(modeLabel!=null)modeLabel.setText(label);
        if(status!=null)status.setText(provider.equals("groq")?"Groq Cloud جاهز عند توفر المفتاح والإنترنت":"Gemini Cloud جاهز عند توفر المفتاح والإنترنت");
    }
    private void showApiSettings(){
        String[] choices={"Groq Cloud – إعداد المفتاح والنموذج","Gemini Cloud – إعداد مفتاح Google", "😈 GOD MODE: "+(godMode?"مفعّل":"متوقف")};
        new AlertDialog.Builder(this).setTitle("مركز TITAN • GOD MODE").setMessage("GOD MODE يسمح تلقائياً بالأوامر التشخيصية وقائمة الصيانة المحددة فقط. الأوامر المدمرة ورفع الصلاحيات تظل محظورة أو تتطلب تدخلاً صريحاً.").setItems(choices,(d,w)->{if(w==0)showGroqSettings();else if(w==1)showGeminiSettings();else{godMode=!godMode;prefs.edit().putBoolean("god_mode",godMode).apply();toast(godMode?"تم تفعيل GOD MODE: تنفيذ ذكي دون تأكيد متكرر":"تم إيقاف GOD MODE");}}).setNegativeButton("إغلاق",null).show();
    }
    private void showGroqSettings(){
        LinearLayout box=column();box.setPadding(4,8,4,2);
        TextView warning=text("مفتاح Groq من Groq Console. استخدم الحصة المجانية ولا تضع المفتاح في GitHub.",12,0xFFFFD08A,false);box.addView(warning);
        EditText key=new EditText(this);key.setSingleLine(true);key.setHint("gsk_... مفتاح Groq");key.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);key.setTextColor(Color.WHITE);key.setHintTextColor(muted);key.setText(ApiKeyStore.get(this));box.addView(key);
        EditText model=new EditText(this);model.setSingleLine(true);model.setHint("openai/gpt-oss-20b");model.setText(cloudModel);model.setTextColor(Color.WHITE);model.setHintTextColor(muted);box.addView(model);
        new AlertDialog.Builder(this).setTitle("إعداد Groq").setView(box).setPositiveButton("حفظ",(d,w)->{String k=key.getText().toString().trim(),m=model.getText().toString().trim();if(!k.isEmpty()&&!k.startsWith("gsk_")){toast("مفتاح Groq يجب أن يبدأ بـ gsk_");return;}try{if(k.isEmpty())ApiKeyStore.clear(this);else ApiKeyStore.put(this,k);}catch(Exception e){toast("تعذر حفظ المفتاح المشفر");return;}if(!m.isEmpty())cloudModel=m;prefs.edit().putString("cloud_model",cloudModel).apply();if(!k.isEmpty())selectProvider("groq");else{toast("لم يتم اختيار محرك؛ اختر Groq أو Gemini وأدخل مفتاح API.");}toast(k.isEmpty()?"تم حذف مفتاح Groq":"تم حفظ Groq");}).setNeutralButton("اختبار الاتصال",(d,w)->{String k=key.getText().toString().trim(),m=model.getText().toString().trim();if(k.isEmpty()||!k.startsWith("gsk_")){toast("أدخل مفتاح Groq صحيحاً");return;}try{ApiKeyStore.put(this,k);}catch(Exception e){toast("تعذر حفظ المفتاح");return;}if(!m.isEmpty())cloudModel=m;final String testModel=cloudModel;aiExecutor.execute(()->{String r=GroqClient.ask(k,testModel,"Reply OK","Be concise.");runOnUiThread(()->new AlertDialog.Builder(this).setTitle(r.startsWith("API_ERROR:")?"فشل الاتصال":"نجح الاتصال").setMessage(r.startsWith("API_ERROR:")?friendlyApiError(r.substring(10)):r).setPositiveButton("حسناً",null).show());});}).setNegativeButton("إغلاق",null).show();
    }
    private void showGeminiSettings(){
        LinearLayout box=column();box.setPadding(4,8,4,2);
        TextView warning=text("أنشئ مفتاح Gemini API من Google AI Studio. الحصة المجانية غير مضمونة لكل الحسابات وقد تكون محدودة. لا تشارك المفتاح.",12,0xFFFFD08A,false);box.addView(warning);
        EditText key=new EditText(this);key.setSingleLine(true);key.setHint("Google Gemini API Key");key.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);key.setTextColor(Color.WHITE);key.setHintTextColor(muted);key.setText(GeminiKeyStore.get(this));box.addView(key);
        EditText model=new EditText(this);model.setSingleLine(true);model.setHint("gemini-3.5-flash-lite");model.setText(geminiModel);model.setTextColor(Color.WHITE);model.setHintTextColor(muted);box.addView(model);
        new AlertDialog.Builder(this).setTitle("إعداد Gemini Cloud").setView(box).setPositiveButton("حفظ وتفعيل",(d,w)->{String k=key.getText().toString().trim(),m=model.getText().toString().trim();if(k.isEmpty()){toast("أدخل مفتاح Gemini أولاً");return;}try{GeminiKeyStore.put(this,k);}catch(Exception e){toast("تعذر تشفير مفتاح Gemini");return;}if(!m.isEmpty())geminiModel=m;prefs.edit().putString("gemini_model",geminiModel).apply();selectProvider("gemini");toast("تم حفظ مفتاح Gemini وتفعيله");}).setNeutralButton("اختبار الاتصال",(d,w)->{String k=key.getText().toString().trim(),m=model.getText().toString().trim();if(k.isEmpty()){toast("أدخل مفتاح Gemini أولاً");return;}try{GeminiKeyStore.put(this,k);}catch(Exception e){toast("تعذر حفظ المفتاح");return;}if(!m.isEmpty())geminiModel=m;final String tm=geminiModel;aiExecutor.execute(()->{String r=GeminiClient.ask(k,tm,"Reply with OK","Be concise.");runOnUiThread(()->new AlertDialog.Builder(this).setTitle(r.startsWith("API_ERROR:")?"فشل الاتصال":"نجح الاتصال").setMessage(r.startsWith("API_ERROR:")?friendlyApiError(r.substring(10)):r).setPositiveButton("حسناً",null).show());});}).setNegativeButton("إغلاق",null).show();
    }
    
    private void showPerformanceSettings(){new AlertDialog.Builder(this).setTitle("إعدادات TITAN Cloud").setMessage("يعتمد الأداء على النموذج السحابي وسرعة الإنترنت وحدود مزود الخدمة. يمكنك تغيير النموذج من إعدادات Groq أو Gemini.").setPositiveButton("معلومات الجهاز",(d,w)->showDeviceInfo()).setNegativeButton("إغلاق",null).show();}
    // Device Control: only documented Android intents and APIs; no root or hidden-control tricks.
    private void showDeviceControl(){
        String[] actions={"تشخيص اتصال الإنترنت","فتح لوحة الإنترنت وWi‑Fi","إعدادات Wi‑Fi","إعدادات Bluetooth","تشغيل الفلاش","التحكم بالصوت","سطوع الشاشة","فتح تطبيق / موقع","تنفيذ مهمة سريعة"};
        new AlertDialog.Builder(this).setTitle("TITAN DEVICE COMMAND • مركز التحكم")
            .setMessage("تحكم آمن بإجراءات الجهاز التي يسمح بها Android. بعض الإعدادات تتطلب موافقتك من النظام.")
            .setItems(actions,(d,w)->{switch(w){case 0:showNetworkDiagnostics();break;case 1:openInternetPanel();break;case 2:openSystemSettings(Settings.ACTION_WIFI_SETTINGS);break;case 3:openBluetoothSettings();break;case 4:toggleTorch();break;case 5:showVolumeControl();break;case 6:showBrightnessControl();break;case 7:showOpenTarget();break;case 8:showQuickTaskRunner();break;}})
            .setNegativeButton("إغلاق",null).show();
    }
    private void openSystemSettings(String action){try{startActivity(new Intent(action));}catch(Exception e){toast("تعذر فتح صفحة الإعدادات على هذا الجهاز");}}
    private void openInternetPanel(){try{if(Build.VERSION.SDK_INT>=29)startActivity(new Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY));else openSystemSettings(Settings.ACTION_WIFI_SETTINGS);}catch(Exception e){openSystemSettings(Settings.ACTION_WIRELESS_SETTINGS);}}
    private void openBluetoothSettings(){openSystemSettings(Settings.ACTION_BLUETOOTH_SETTINGS);}
    private String networkSummary(){
        StringBuilder b=new StringBuilder();
        try{ConnectivityManager cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);Network n=cm==null?null:cm.getActiveNetwork();NetworkCapabilities c=n==null||cm==null?null:cm.getNetworkCapabilities(n);
            if(c==null){b.append("الحالة: لا يوجد اتصال شبكة نشط\n");return b.toString();}
            boolean internet=c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);boolean validated=c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
            b.append("الشبكة: متصلة\nالإنترنت متاح حسب النظام: ").append(internet?"نعم":"لا").append("\nالاتصال تم التحقق منه: ").append(validated?"نعم":"لا").append("\nالنوع: ");
            if(c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))b.append("Wi‑Fi");else if(c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR))b.append("بيانات الهاتف");else if(c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))b.append("Ethernet");else if(c.hasTransport(NetworkCapabilities.TRANSPORT_VPN))b.append("VPN");else b.append("آخر");
        }catch(Exception e){b.append("تعذر قراءة حالة الشبكة: ").append(e.getClass().getSimpleName());}return b.toString();
    }
    private void showNetworkDiagnostics(){
        String summary=networkSummary()+"\n\nاختبار HTTPS فعلي: يرسل طلب HEAD إلى صفحة عامة دون إرسال بياناتك الشخصية.";
        new AlertDialog.Builder(this).setTitle("تشخيص الشبكة والإنترنت").setMessage(summary).setPositiveButton("اختبار HTTPS",(d,w)->runHttpsTest()).setNeutralButton("إعدادات الإنترنت",(d,w)->openInternetPanel()).setNegativeButton("إغلاق",null).show();
    }
    private void runHttpsTest(){
        toast("جارٍ اختبار الاتصال الآمن…");
        aiExecutor.execute(()->{long start=android.os.SystemClock.elapsedRealtime();String result;
            try{java.net.HttpURLConnection c=(java.net.HttpURLConnection)new java.net.URL("https://www.google.com/generate_204").openConnection();c.setRequestMethod("GET");c.setConnectTimeout(6000);c.setReadTimeout(6000);c.setInstanceFollowRedirects(false);int code=c.getResponseCode();c.disconnect();long ms=android.os.SystemClock.elapsedRealtime()-start;result="نجح اتصال HTTPS. HTTP "+code+" • "+ms+" ms";}
            catch(Exception e){result="فشل اختبار HTTPS: "+e.getClass().getSimpleName()+". تحقق من الشبكة أو VPN أو DNS.";}
            final String msg=result;runOnUiThread(()->new AlertDialog.Builder(this).setTitle("نتيجة اختبار الإنترنت").setMessage(msg+"\n\n"+networkSummary()).setPositiveButton("حسناً",null).show());
        });
    }
    private void toggleTorch(){
        if(Build.VERSION.SDK_INT<23){toast("الفلاش غير مدعوم في إصدار Android هذا");return;}
        if(checkSelfPermission(android.Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{android.Manifest.permission.CAMERA},91);return;}
        try{CameraManager cm=(CameraManager)getSystemService(CAMERA_SERVICE);String[] ids=cm.getCameraIdList();if(ids.length==0){toast("لا توجد كاميرا متاحة للفلاش");return;}String id=null;for(String x:ids){android.hardware.camera2.CameraCharacteristics ch=cm.getCameraCharacteristics(x);Boolean flash=ch.get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE);Integer facing=ch.get(android.hardware.camera2.CameraCharacteristics.LENS_FACING);if(Boolean.TRUE.equals(flash)&&facing!=null&&facing==android.hardware.camera2.CameraCharacteristics.LENS_FACING_BACK){id=x;break;}}if(id==null){toast("لا يوجد فلاش خلفي متاح");return;}boolean on=prefs.getBoolean("torch_on",false);cm.setTorchMode(id,!on);prefs.edit().putBoolean("torch_on",!on).apply();toast(!on?"تم تشغيل الفلاش":"تم إيقاف الفلاش");}catch(Exception e){toast("تعذر التحكم بالفلاش: "+e.getClass().getSimpleName());}
    }
    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] grantResults){super.onRequestPermissionsResult(requestCode,permissions,grantResults);if(requestCode==91&&grantResults.length>0&&grantResults[0]==PackageManager.PERMISSION_GRANTED)toggleTorch();else if(requestCode==91)toast("لم تمنح إذن الكاميرا؛ لم يتم تشغيل الفلاش");}
    private void showVolumeControl(){
        AudioManager am=(AudioManager)getSystemService(AUDIO_SERVICE);if(am==null)return;int max=am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);SeekBar seek=new SeekBar(this);seek.setMax(max);seek.setProgress(am.getStreamVolume(AudioManager.STREAM_MUSIC));TextView label=text("مستوى صوت الوسائط: "+seek.getProgress()+" / "+max,13,Color.WHITE,true);label.setGravity(Gravity.CENTER);seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int p,boolean user){label.setText("مستوى صوت الوسائط: "+p+" / "+max);if(user)am.setStreamVolume(AudioManager.STREAM_MUSIC,p,0);}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});LinearLayout box=column();box.setPadding(20,12,20,8);box.addView(label);box.addView(seek);new AlertDialog.Builder(this).setTitle("التحكم بالصوت").setView(box).setPositiveButton("تم",null).show();
    }
    private void showBrightnessControl(){
        if(!Settings.System.canWrite(this)){new AlertDialog.Builder(this).setTitle("إذن سطوع الشاشة").setMessage("يتطلب تعديل السطوع إذن Android الخاص بتعديل إعدادات النظام. سيتم فتح صفحة الإذن الرسمية.").setPositiveButton("فتح الإذن",(d,w)->{try{Intent i=new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,Uri.parse("package:"+getPackageName()));startActivity(i);}catch(Exception e){toast("تعذر فتح إعداد الإذن");}}).setNegativeButton("إلغاء",null).show();return;}
        int current=Settings.System.getInt(getContentResolver(),Settings.System.SCREEN_BRIGHTNESS,128);SeekBar seek=new SeekBar(this);seek.setMax(255);seek.setProgress(current);TextView label=text("سطوع الشاشة: "+current+" / 255",13,Color.WHITE,true);label.setGravity(Gravity.CENTER);seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int v,boolean user){label.setText("سطوع الشاشة: "+v+" / 255");if(user)try{Settings.System.putInt(getContentResolver(),Settings.System.SCREEN_BRIGHTNESS,v);}catch(Exception ignored){}}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});LinearLayout box=column();box.setPadding(20,12,20,8);box.addView(label);box.addView(seek);new AlertDialog.Builder(this).setTitle("سطوع الشاشة").setView(box).setPositiveButton("تم",null).show();
    }
    private void showOpenTarget(){
        EditText target=new EditText(this);target.setSingleLine(true);target.setTextColor(Color.WHITE);target.setHintTextColor(muted);target.setHint("اسم موقع أو رابط HTTPS أو بحث");
        new AlertDialog.Builder(this).setTitle("فتح موقع أو بحث على الإنترنت").setMessage("سيفتح الرابط في المتصفح الافتراضي بعد تأكيدك.").setView(target).setPositiveButton("فتح",(d,w)->{String value=target.getText().toString().trim();if(value.isEmpty())return;String url;if(value.matches("(?i)^https?://.*"))url=value;else if(value.contains(".")&&!value.contains(" "))url="https://"+value;else url="https://www.google.com/search?q="+Uri.encode(value);try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(Exception e){toast("لا يوجد متصفح متاح");}}).setNegativeButton("إلغاء",null).show();
    }
    private void showQuickTaskRunner(){
        String[] tasks={"فتح إعدادات الإنترنت","فتح إعدادات Wi‑Fi","فتح إعدادات Bluetooth","فتح YouTube","فتح خرائط Google","فتح موقع Google","تشغيل / إيقاف الفلاش","فحص اتصال الإنترنت"};
        new AlertDialog.Builder(this).setTitle("TITAN TASK RUNNER • تنفيذ مهمة").setMessage("اختر مهمة مسموحاً بها. سيطلب TITAN التأكيد قبل تنفيذها.").setItems(tasks,(d,w)->confirmAndRunTask(w,tasks[w])).setNegativeButton("إغلاق",null).show();
    }
    private void confirmAndRunTask(int task,String label){new AlertDialog.Builder(this).setTitle("تأكيد تنفيذ المهمة").setMessage("هل تريد تنفيذ: "+label+"؟").setPositiveButton("تنفيذ",(d,w)->{switch(task){case 0:openInternetPanel();break;case 1:openSystemSettings(Settings.ACTION_WIFI_SETTINGS);break;case 2:openBluetoothSettings();break;case 3:openWeb("https://www.youtube.com");break;case 4:openWeb("https://maps.google.com");break;case 5:openWeb("https://www.google.com");break;case 6:toggleTorch();break;case 7:showNetworkDiagnostics();break;}}).setNegativeButton("إلغاء",null).show();}
    private void openWeb(String url){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(Exception e){toast("لا يوجد تطبيق مناسب لفتح الرابط");}}

    private void showDeviceInfo(){android.app.ActivityManager.MemoryInfo mi=new android.app.ActivityManager.MemoryInfo();((android.app.ActivityManager)getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(mi);String msg="المعالجات المنطقية: "+Runtime.getRuntime().availableProcessors()+"\nالذاكرة المتاحة: "+formatBytes(mi.availMem)+"\nالنمط: Cloud Only";new AlertDialog.Builder(this).setTitle("معلومات الجهاز").setMessage(msg).setPositiveButton("حسناً",null).show();}

    // TITAN GOD MODE: auto-run a narrow, validated set of read-only and routine maintenance commands.
    private static final String TERMUX_PACKAGE="com.termux";
    private static final String TERMUX_HOME="/data/data/com.termux/files/home";
    private boolean termuxReadyOrGuide(){
        if(!isTermuxInstalled()){toast("ثبّت Termux وافتحه مرة واحدة أولاً");return false;}
        if(Build.VERSION.SDK_INT>=23&&checkSelfPermission("com.termux.permission.RUN_COMMAND")!=PackageManager.PERMISSION_GRANTED){toast("امنح TITAN إذن Run commands in Termux ثم أعد المحاولة");openAppPermissionSettings();return false;}
        return true;
    }
    private void showTermuxControlCenter(){
        if(!termuxReadyOrGuide())return;
        String[] actions={"فحص بيئة Termux والنسخ","عرض الحزم المثبتة","البحث عن حزمة","تثبيت حزمة","تحديث قوائم الحزم","ترقية الحزم المثبتة","فحص Python وPip","معلومات النظام والموارد","فحص الشبكة المحلية","عرض مساحة التخزين","حالة البطارية","معلومات Wi-Fi","فحص أدوات التطوير","عرض العمليات النشطة","فتح سجل الأوامر","إرشادات الربط والصلاحيات","إيقاف سلسلة الفحص الحالية","مستكشف ملفات مساحة Termux","فحص سلامة الحزم وقاعدة dpkg","تحليل استهلاك مجلدات HOME","إنشاء نسخة احتياطية لـ HOME","لوحة بيئة العمل والمشاريع","فحص أدوات التطوير المتقدمة","🤖 الوكيل المستقل • خطط تنفيذ جاهزة","🩺 TITAN PROJECT DOCTOR 8.4 • تشخيص المشروع"};
        new AlertDialog.Builder(this).setTitle("TITAN • مركز تحكم Termux").setItems(actions,(d,w)->{
            switch(w){
                case 0:dispatchTermuxCommand("termux-info",TERMUX_HOME,true);break;
                case 1:dispatchTermuxCommand("pkg list-installed",TERMUX_HOME,true);break;
                case 2:showPackageSearch();break;
                case 3:showPackageInstall();break;
                case 4:dispatchTermuxCommand("pkg update -y",TERMUX_HOME,true);break;
                case 5:dispatchTermuxCommand("pkg upgrade -y",TERMUX_HOME,true);break;
                case 6:enqueueTermuxCommands(new String[]{"python --version","pip --version","pip list"},"فحص Python وPip");break;
                case 7:enqueueTermuxCommands(new String[]{"uname -a","df -h","free -h","uptime"},"معلومات النظام والموارد");break;
                case 8:enqueueTermuxCommands(new String[]{"ip -brief addr","ip route","ip link","termux-wifi-connectioninfo"},"فحص الشبكة المحلية");break;
                case 9:dispatchTermuxCommand("df -h",TERMUX_HOME,true);break;
                case 10:dispatchTermuxCommand("termux-battery-status",TERMUX_HOME,true);break;
                case 11:dispatchTermuxCommand("termux-wifi-connectioninfo",TERMUX_HOME,true);break;
                case 12:enqueueTermuxCommands(new String[]{"git --version","python --version","pip --version","node --version","npm --version","clang --version","cmake --version","java -version"},"فحص أدوات التطوير");break;
                case 13:dispatchTermuxCommand("ps aux",TERMUX_HOME,true);break;
                case 14:showTermuxHistory();break;
                case 15:showTermuxSetupGuide();break;
                case 16:stopTermuxQueue("طلب المستخدم إيقاف السلسلة");break;
                case 17:showTermuxFileExplorer();break;
                case 18:enqueueTermuxCommands(new String[]{"dpkg --audit","pkg check"},"فحص سلامة الحزم");break;
                case 19:dispatchTermuxCommand("du -h -d 1 /data/data/com.termux/files/home",TERMUX_HOME,true);break;
                case 20:confirmTermuxBackup();break;
                case 21:enqueueTermuxCommands(new String[]{"pwd","ls -lah","du -h -d 1 /data/data/com.termux/files/home","git status --short"},"لوحة بيئة العمل والمشاريع");break;
                case 22:enqueueTermuxCommands(new String[]{"python --version","pip --version","git --version","git status --short","git branch --show-current","git log -5 --oneline","git diff --stat","node --version","npm --version","clang --version","cmake --version","java -version"},"فحص أدوات التطوير المتقدمة");break;
                case 23:showAutonomousAgent();break;
                case 24:showProjectDoctor();break;
            }
        }).setNegativeButton("إغلاق",null).show();
    }

    // AUTONOMOUS AGENT 8.3: curated multi-step workflows using only validated read-only commands.
    private void showAutonomousAgent(){
        String[] missions={"تدقيق شامل لبيئة Termux","فحص مشروع Python الحالي","فحص مشروع Node.js الحالي","مراجعة Git والتغييرات","تحليل التخزين والعمليات"};
        String[] descriptions={
          "يعرض إصدار النظام، المساحة، الذاكرة، الحزم، الشبكة وأدوات التطوير.",
          "يفحص Python وPip والحزم المثبتة ومعلومات مجلد العمل دون تعديل الملفات.",
          "يفحص Node وnpm وإصداراتهما وقائمة ملفات المشروع وحالة Git.",
          "يعرض حالة المستودع والفرع وآخر الالتزامات وملخص التغييرات فقط.",
          "يفحص المساحة وأحجام مجلد HOME والعمليات النشطة ومدة التشغيل."
        };
        new AlertDialog.Builder(this).setTitle("🤖 TITAN AUTONOMOUS AGENT 8.3")
          .setMessage("اختر مهمة متعددة الخطوات. سيعرض TITAN نتائج كل أمر قبل الانتقال إلى التالي. هذه المهام للقراءة والتشخيص فقط ولا تعدّل ملفاتك أو تثبّت حزمًا.\n\nيمكن إيقاف سلسلة التنفيذ من مركز Termux في أي وقت.")
          .setItems(missions,(d,w)->new AlertDialog.Builder(this).setTitle(missions[w]).setMessage(descriptions[w]+"\n\nبدء المهمة الآن؟")
            .setPositiveButton("ابدأ المهمة",(x,y)->runAutonomousMission(w))
            .setNegativeButton("رجوع",(x,y)->showAutonomousAgent()).show())
          .setNegativeButton("إغلاق",null).show();
    }
    private void runAutonomousMission(int mission){
        String[] commands; String label;
        switch(mission){
          case 0: label="الوكيل المستقل • تدقيق شامل"; commands=new String[]{"pwd","uname -a","uptime","free -h","df -h","pkg list-installed","ip -brief addr","ip route","python --version","pip --version","git --version","node --version","npm --version","clang --version","cmake --version","java -version"}; break;
          case 1: label="الوكيل المستقل • Python"; commands=new String[]{"pwd","ls -lah","python --version","pip --version","pip list","pip freeze","which python","which pip"}; break;
          case 2: label="الوكيل المستقل • Node.js"; commands=new String[]{"pwd","ls -lah","node --version","npm --version","which node","which npm","git status --short"}; break;
          case 3: label="الوكيل المستقل • Git"; commands=new String[]{"pwd","git --version","git status --short","git branch --show-current","git log -5 --oneline","git diff --stat","git diff --name-only","git remote -v"}; break;
          case 4: label="الوكيل المستقل • الموارد"; commands=new String[]{"df -h","du -h -d 1 /data/data/com.termux/files/home","free -h","uptime","ps aux"}; break;
          default: return;
        }
        addMessage("🤖 بدأ الوكيل المستقل: "+label+"\nسيتم تنفيذ سلسلة فحوص قراءة فقط، وقد تظهر أخطاء طبيعية إذا لم تكن أداة معينة مثبتة أو لم يكن المجلد مستودع Git.",false);
        enqueueTermuxCommands(commands,label);
    }


    // PROJECT DOCTOR 8.4: read-only project diagnostics; no automatic file mutation.
    private void showProjectDoctor(){
        String[] plans={"فحص شامل للمشروع الحالي","تدقيق Python","تدقيق Git والتغييرات","تدقيق بيئة Node.js"};
        String[] info={
          "يفحص الملفات الأساسية، حالة Git، سلامة المسافات في التغييرات، وإصدارات أدوات التطوير.",
          "يفحص إصدار Python وPip واعتماديات Python المثبتة دون تثبيت أو حذف أي حزمة.",
          "يفحص حالة المستودع والفرع وآخر الالتزامات والتغييرات ومشاكل whitespace.",
          "يفحص وجود Node.js وnpm ومعلومات المجلد الحالي دون تعديل ملفات المشروع."
        };
        new AlertDialog.Builder(this).setTitle("🩺 TITAN PROJECT DOCTOR 8.4")
          .setMessage("طبيب المشاريع يفحص ويجمع الأدلة أولاً. لا يغيّر ملفاتك تلقائياً ولا يحذف أو يثبت شيئاً. بعد التقرير يمكنك اختيار إصلاح مقترح ومراجعته يدوياً.")
          .setItems(plans,(d,w)->new AlertDialog.Builder(this).setTitle(plans[w]).setMessage(info[w]+"\n\nتشغيل الفحص الآن؟")
            .setPositiveButton("ابدأ التشخيص",(x,y)->runProjectDoctor(w))
            .setNegativeButton("رجوع",(x,y)->showProjectDoctor()).show())
          .setNegativeButton("إغلاق",null).show();
    }
    private void runProjectDoctor(int plan){
        String label; String[] commands;
        switch(plan){
          case 0:
            label="PROJECT DOCTOR • فحص شامل";
            commands=new String[]{"pwd","ls -lah","git --version","git status --short","git diff --check","git diff --stat","python --version","pip --version","pip check","node --version","npm --version"};
            break;
          case 1:
            label="PROJECT DOCTOR • Python";
            commands=new String[]{"pwd","ls -lah","python --version","which python","pip --version","pip check","pip list"};
            break;
          case 2:
            label="PROJECT DOCTOR • Git";
            commands=new String[]{"pwd","git status --short","git branch --show-current","git log -5 --oneline","git diff --check","git diff --stat","git diff --name-only"};
            break;
          case 3:
            label="PROJECT DOCTOR • Node.js";
            commands=new String[]{"pwd","ls -lah","node --version","npm --version","which node","which npm","git status --short"};
            break;
          default:return;
        }
        addMessage("🩺 بدأ TITAN PROJECT DOCTOR: "+label+
          "\nالمرحلة 1: جمع معلومات للقراءة فقط. إذا ظهر خطأ، سيُعرض كما هو ولن يحاول الوكيل إخفاءه أو تنفيذ إصلاح غير معتمد.",false);
        enqueueTermuxCommands(commands,label);
    }

    private void showTermuxFileExplorer(){
        EditText field=new EditText(this);field.setSingleLine(true);field.setText("/data/data/com.termux/files/home");
        field.setHint("مسار داخل Termux HOME");
        new AlertDialog.Builder(this).setTitle("مستكشف ملفات Termux")
          .setMessage("استعراض الملفات والمجلدات فقط. المسارات خارج HOME غير مسموحة من هذه الواجهة.")
          .setView(field).setPositiveButton("استعراض",(d,w)->{
              String path=field.getText().toString().trim();
              String home=TERMUX_HOME;
              if(!(path.equals(home)||path.startsWith(home+"/")) || !path.matches("[A-Za-z0-9_./ -]{1,240}") || path.contains("..")){
                  toast("المسار غير صالح أو خارج مجلد HOME");return;
              }
              dispatchTermuxCommand("ls -lah -- \""+path+"\"",home,true);
          }).setNegativeButton("إلغاء",null).show();
    }
    private void confirmTermuxBackup(){
        String command="mkdir -p ~/titan-backups && tar -czf ~/titan-backups/home-$(date +%Y%m%d-%H%M%S).tar.gz --exclude=home/titan-backups -C /data/data/com.termux/files home";
        new AlertDialog.Builder(this).setTitle("نسخ احتياطي لـ Termux HOME")
          .setMessage("سيتم إنشاء أرشيف مضغوط داخل ~/titan-backups. قد يحتاج مساحة تخزين إضافية. لن يتم رفع البيانات إلى الإنترنت.")
          .setPositiveButton("إنشاء النسخة",(d,w)->runTermuxCommand(command,TERMUX_HOME,true))
          .setNegativeButton("إلغاء",null).show();
    }
    private void showPackageSearch(){
        EditText field=new EditText(this);field.setSingleLine(true);field.setHint("اسم الحزمة مثل git أو python");
        new AlertDialog.Builder(this).setTitle("البحث في مستودعات Termux").setView(field).setPositiveButton("بحث",(d,w)->{
            String name=field.getText().toString().trim().toLowerCase(Locale.ROOT);
            if(!name.matches("[a-z0-9+._-]{1,80}")){toast("اسم الحزمة غير صالح");return;}
            dispatchTermuxCommand("pkg search "+name,TERMUX_HOME,true);
        }).setNegativeButton("إلغاء",null).show();
    }
    private void showPackageInstall(){
        EditText field=new EditText(this);field.setSingleLine(true);field.setHint("اسم الحزمة المراد تثبيتها");
        new AlertDialog.Builder(this).setTitle("تثبيت حزمة Termux").setMessage("سيتم تثبيت الحزمة بالاسم المحدد فقط، دون أوامر إضافية.").setView(field).setPositiveButton("تثبيت",(d,w)->{
            String name=field.getText().toString().trim().toLowerCase(Locale.ROOT);
            if(!name.matches("[a-z0-9+._-]{1,80}")){toast("اسم الحزمة غير صالح");return;}
            dispatchTermuxCommand("pkg install -y "+name,TERMUX_HOME,true);
        }).setNegativeButton("إلغاء",null).show();
    }
    private void showTermuxSetupGuide(){
        new AlertDialog.Builder(this).setTitle("إعداد الربط مع Termux").setMessage("1) افتح Termux مرة واحدة.\n2) في ~/.termux/termux.properties أضف: allow-external-apps = true\n3) أعد تشغيل Termux.\n4) امنح TITAN إذن Run commands in Termux من إعدادات Android.\n\nلا يستطيع TITAN تجاوز صلاحيات Android أو منح Root.").setPositiveButton("إعدادات TITAN",(d,w)->openAppPermissionSettings()).setNegativeButton("إغلاق",null).show();
    }
    private void runTermuxHealthCheck(){
        if(!termuxReadyOrGuide())return;
        String[] checks={"termux-info","uname -a","df -h","free -h","termux-battery-status","ip -brief addr","ip route","python --version","pip --version","git --version","git status --short","git branch --show-current","git log -5 --oneline","git diff --stat","node --version","npm --version"};
        enqueueTermuxCommands(checks,"الفحص الشامل للنظام وبيئة التطوير");
    }
    private void enqueueTermuxCommands(String[] commands,String title){
        if(!termuxReadyOrGuide())return;
        if(termuxQueueRunning||!termuxCommandQueue.isEmpty()){
            toast("هناك سلسلة أوامر قيد التنفيذ؛ انتظر اكتمالها أولاً.");return;
        }
        for(String command:commands)if(isAutoSafeTermuxCommand(command))termuxCommandQueue.addLast(command);
        termuxQueueTotal=termuxCommandQueue.size();
        if(termuxQueueTotal==0){toast("لا توجد أوامر آمنة في هذه المهمة");return;}
        termuxQueueRunning=true;
        addMessage("⚙️ TITAN • "+title+"\nسيتم تنفيذ "+termuxQueueTotal+" اختباراً بالتتابع، ولن يبدأ الاختبار التالي قبل وصول نتيجة السابق.",false);
        runNextQueuedTermuxCommand();
    }
    private void runNextQueuedTermuxCommand(){
        if(!termuxQueueRunning)return;
        String next=termuxCommandQueue.pollFirst();
        if(next==null){termuxQueueRunning=false;addMessage("✅ اكتملت سلسلة Termux: "+termuxQueueTotal+" أمر/اختبار.",false);termuxQueueTotal=0;return;}
        int done=termuxQueueTotal-termuxCommandQueue.size();
        addMessage("⏳ اختبار Termux "+done+" / "+termuxQueueTotal+"\n$ "+next,false);
        runTermuxCommand(next,TERMUX_HOME,true);
    }
    private void addTermuxHistory(String entry){
        try{org.json.JSONArray a=new org.json.JSONArray(prefs.getString("termux_history","[]"));a.put(entry);while(a.length()>40){org.json.JSONArray b=new org.json.JSONArray();for(int i=1;i<a.length();i++)b.put(a.get(i));a=b;}prefs.edit().putString("termux_history",a.toString()).apply();}catch(Exception ignored){}
    }
    private void showTermuxHistory(){
        try{org.json.JSONArray a=new org.json.JSONArray(prefs.getString("termux_history","[]"));StringBuilder b=new StringBuilder();for(int i=a.length()-1;i>=0;i--)b.append(a.optString(i)).append("\n\n");if(b.length()==0)b.append("لا يوجد سجل أوامر بعد.");new AlertDialog.Builder(this).setTitle("سجل أوامر Termux • آخر 40 عملية").setMessage(b.toString()).setPositiveButton("إغلاق",null).setNeutralButton("مسح السجل",(d,w)->prefs.edit().remove("termux_history").apply()).show();}catch(Exception e){toast("تعذر قراءة السجل");}
    }
    private static final String TERMUX_BASH="/data/data/com.termux/files/usr/bin/bash";
    private boolean isTermuxInstalled(){try{getPackageManager().getPackageInfo(TERMUX_PACKAGE,0);return true;}catch(Exception e){return false;}}

    private boolean isBlockedTermuxCommand(String command){
        String l=command.toLowerCase(Locale.ROOT), compact=l.replaceAll("\\s+","");
        return l.matches("(?s).*\\brm\\s+(-[a-z]*r[a-z]*f|-rf)\\s+(/|~|\\$home).* ".trim())
          || l.matches("(?s).*\\b(mkfs|wipefs|fdisk|parted)\\b.*")
          || l.matches("(?s).*\\bdd\\s+if=.*") || compact.contains(":(){:|:&};:")
          || l.matches("(?s).*\\b(su|sudo|tsu)\\b.*")
          || l.contains("chmod -r 777 /") || l.contains("chown -r")
          || l.contains("/dev/block") || l.contains("/dev/sda")
          || l.matches("(?s).*\\b(curl|wget)\\b.*\\|.*\\b(sh|bash)\\b.*");
    }

    private boolean hasShellControl(String c){
        return c.isEmpty() || c.length()>1200 || c.indexOf('\n')>=0 || c.indexOf('\r')>=0
          || c.matches("(?s).*[;&|<>`$].*");
    }

    private boolean isAutoSafeTermuxCommand(String command){
        String c=command.trim(), l=c.toLowerCase(Locale.ROOT);
        if(hasShellControl(c))return false;
        String[] exact={"pwd","ls","ls -lah","whoami","id","uname","uname -a","date","df","df -h","du","free","free -h","uptime","ps","ps aux","top -b -n 1","termux-info","python --version","python -V","pip --version","pip -V","pip list","pip freeze","pip check","git diff --check","getprop","ip addr","ip -brief addr","ip -4 addr","ip route","ip link","ifconfig","netstat -rn","ss -tuln","pkg list-installed","pkg check","pkg show","dpkg -l","dpkg --audit","cat /proc/version","cat /etc/os-release","termux-battery-status","termux-wifi-connectioninfo","git --version","git status --short","git branch --show-current","git log -5 --oneline","git diff --stat","node --version","npm --version","clang --version","cmake --version","java -version"};
        for(String allowed:exact)if(l.equals(allowed))return true;
        if(l.matches("(which|command -v) [a-z0-9+._-]{1,80}"))return true;
        if(l.matches("du -h -d 1 /data/data/com\\.termux/files/home"))return true;
        // BEAST MODE: broader read-only inspection. No shell operators, pipes, redirects or substitutions.
        if(l.matches("(cat|head|tail|wc|file|stat|basename|dirname|realpath) [~/A-Za-z0-9_./ -]{1,220}"))return true;
        if(l.matches("(head|tail) -n [0-9]{1,4} [~/A-Za-z0-9_./ -]{1,200}"))return true;
        if(l.matches("(grep|rg) (-n )?[A-Za-z0-9_./:-]{1,100} [~/A-Za-z0-9_./ -]{1,180}"))return true;
        if(l.matches("git (status --short|branch --show-current|log -[0-9]{1,2} --oneline|diff --stat|diff --name-only|remote -v)"))return true;
        if(l.matches("pip (show|check) [A-Za-z0-9_.-]{1,80}"))return true;
        if(l.matches("pkg (search|show) [a-z0-9+._-]{1,80}"))return true;
        if(l.matches("nmap -sn (192\\.168\\.|10\\.|172\\.(1[6-9]|2[0-9]|3[01])\\.).*"))return true;
        // GOD MODE maintenance allow-list. Package names only; no custom flags or shell syntax.
        if(godMode&&(l.equals("pkg update")||l.equals("pkg update -y")))return true;
        if(godMode&&l.equals("pkg upgrade -y"))return true;
        if(godMode&&l.matches("pkg install -y [a-z0-9+._-]{1,80}"))return true;
        return false;
    }

    private void dispatchTermuxCommand(String command,String workdir,boolean background){
        if(isBlockedTermuxCommand(command)){
            addMessage("⛔ حظر GOD MODE الأمر لأنه قد يتلف النظام أو يحاول تجاوز الصلاحيات. لم يتم إرساله إلى Termux.",false);return;
        }
        if(isAutoSafeTermuxCommand(command)){
            addMessage((godMode?"😈 GOD MODE • تنفيذ تلقائي مسموح":"تنفيذ تلقائي آمن")+" في Termux:\n$ "+command,false);
            runTermuxCommand(command,workdir,background);return;
        }
        new AlertDialog.Builder(this).setTitle("مراجعة أمر Termux")
          .setMessage("الأمر خارج قائمة التنفيذ التلقائي المحددة. لم يُنفذ بعد:\n\n$ "+command+"\n\nيمكنك مراجعة أثره قبل السماح به.")
          .setPositiveButton("تنفيذ هذه المرة",(d,w)->runTermuxCommand(command,workdir,background))
          .setNegativeButton("إلغاء",null).show();
    }
    private void stopTermuxQueue(String reason){
        if(termuxQueueRunning){termuxCommandQueue.clear();termuxQueueRunning=false;termuxQueueTotal=0;addMessage("⛔ أوقف TITAN سلسلة الأوامر: "+reason,false);}
    }
    private void runTermuxCommand(String command,String workdir,boolean background){
        if(!isTermuxInstalled()){toast("Termux غير مثبت");stopTermuxQueue("Termux غير مثبت");return;}
        if(Build.VERSION.SDK_INT>=23&&checkSelfPermission("com.termux.permission.RUN_COMMAND")!=PackageManager.PERMISSION_GRANTED){toast("امنح TITAN إذن Run commands in Termux من إعدادات التطبيق");openAppPermissionSettings();stopTermuxQueue("إذن RUN_COMMAND غير متاح");return;}
        try{
            Intent intent=new Intent("com.termux.RUN_COMMAND");intent.setClassName(TERMUX_PACKAGE,"com.termux.app.RunCommandService");
            intent.putExtra("com.termux.RUN_COMMAND_PATH",TERMUX_BASH);
            intent.putExtra("com.termux.RUN_COMMAND_ARGUMENTS",new String[]{"-lc",command});
            intent.putExtra("com.termux.RUN_COMMAND_WORKDIR",workdir);
            intent.putExtra("com.termux.RUN_COMMAND_BACKGROUND",background);
            intent.putExtra("com.termux.RUN_COMMAND_COMMAND_LABEL","TITAN: "+command.substring(0,Math.min(48,command.length())));
            intent.putExtra("com.termux.RUN_COMMAND_COMMAND_DESCRIPTION","Command requested by user through TITAN");
            if(background){
                Intent resultIntent=new Intent(this,TermuxResultService.class);
                int id=termuxExecutionId++;
                int flags=PendingIntent.FLAG_ONE_SHOT|(Build.VERSION.SDK_INT>=Build.VERSION_CODES.S?PendingIntent.FLAG_MUTABLE:0);
                PendingIntent pending=PendingIntent.getService(this,id,resultIntent,flags);
                intent.putExtra("com.termux.RUN_COMMAND_PENDING_INTENT",pending);
            }else intent.putExtra("com.termux.RUN_COMMAND_SESSION_ACTION","0");
            startService(intent);prefs.edit().putString("termux_last_command",command).apply();addTermuxHistory("["+new java.text.SimpleDateFormat("MM-dd HH:mm:ss",Locale.US).format(new Date())+"] $ "+command);
            toast(background?"أُرسل الأمر إلى Termux؛ ستظهر النتيجة هنا":"تم فتح جلسة Termux بالأمر");
        }catch(SecurityException e){toast("رفض Termux الأمر. تحقق من RUN_COMMAND وallow-external-apps.");stopTermuxQueue("رفض Termux تنفيذ الأمر");}
        catch(Exception e){toast("تعذر إرسال الأمر: "+e.getClass().getSimpleName());stopTermuxQueue("تعذر إرسال الأمر");}
    }

    private void openAppPermissionSettings(){
        try{Intent i=new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName()));startActivity(i);}
        catch(Exception e){toast("تعذر فتح إعدادات التطبيق");}
    }

    // MONSTER CORE: user-selected, allowlisted Android tasks with confirmation at every step.
    private static final String[] MONSTER_TASKS={"فحص حالة الشبكة (قراءة فقط)","نسخ تقرير تدقيق النظام","عرض ملخص أداء الجهاز","ضبط صوت الوسائط إلى 50%","تشغيل / إيقاف الفلاش","فتح لوحة الإنترنت","فتح إعدادات Wi‑Fi","فتح إعدادات Bluetooth","فتح YouTube","فتح خرائط Google"};
    private void showMonsterCore(){
        String history=prefs.getString("monster_history","لا توجد عمليات سابقة.");
        String state=monsterSequenceRunning?"\n\nالحالة: توجد سلسلة مهام قيد التنفيذ.":"\n\nالحالة: جاهز لتنفيذ سلسلة مهام بموافقة منفصلة لكل خطوة.";
        new AlertDialog.Builder(this).setTitle("😈 TITAN GOD MODE 9,999,999")
          .setMessage("مركز تنفيذ المهام المتسلسلة\n• اختيار عدة إجراءات مسموح بها.\n• تأكيد مستقل قبل كل إجراء.\n• تخطي خطوة أو إيقاف السلسلة فوراً.\n• حفظ سجل آخر العمليات محلياً.\n• لا يوجد تحكم خفي أو تجاوز لصلاحيات Android."+state+"\n\nآخر سجل:\n"+history)
          .setPositiveButton("إنشاء سلسلة مهام",(d,w)->selectMonsterTasks())
          .setNeutralButton("إيقاف التنفيذ",(d,w)->{monsterSequenceRunning=false;monsterSequenceId++;toast("تم إيقاف سلسلة المهام");})
          .setNegativeButton("إغلاق",null).show();
    }
    private void selectMonsterTasks(){
        boolean[] checked=new boolean[MONSTER_TASKS.length];
        new AlertDialog.Builder(this).setTitle("اختر تسلسل المهام")
          .setMultiChoiceItems(MONSTER_TASKS,checked,(d,w,on)->checked[w]=on)
          .setPositiveButton("مراجعة وبدء",(d,w)->{
              ArrayList<Integer> queue=new ArrayList<>();for(int i=0;i<checked.length;i++)if(checked[i])queue.add(i);
              if(queue.isEmpty()){toast("اختر مهمة واحدة على الأقل");return;}
              StringBuilder preview=new StringBuilder("سيتم تنفيذ الخطوات التالية بالترتيب، مع طلب موافقتك قبل كل خطوة:\n\n");
              for(int i=0;i<queue.size();i++)preview.append(i+1).append(". ").append(MONSTER_TASKS[queue.get(i)]).append("\n");
              new AlertDialog.Builder(this).setTitle("مراجعة خطة MONSTER").setMessage(preview.toString())
                .setPositiveButton("اعتماد الخطة",(x,y)->startMonsterSequence(queue))
                .setNegativeButton("رجوع",(x,y)->selectMonsterTasks()).show();
          }).setNegativeButton("إلغاء",null).show();
    }
    private void startMonsterSequence(ArrayList<Integer> queue){
        monsterSequenceRunning=true;final int id=++monsterSequenceId;
        StringBuilder log=new StringBuilder("TITAN MONSTER CORE • ").append(new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.US).format(new Date())).append("\n");
        runMonsterStep(queue,0,id,log);
    }
    private void runMonsterStep(ArrayList<Integer> queue,int index,int id,StringBuilder log){
        if(!monsterSequenceRunning||id!=monsterSequenceId)return;
        if(index>=queue.size()){monsterSequenceRunning=false;saveMonsterHistory(log.toString()+"\nالنتيجة: اكتملت جميع الخطوات المحددة.");toast("اكتملت سلسلة MONSTER");showMonsterResult(log.toString()+"\nاكتملت السلسلة.");return;}
        int task=queue.get(index);String title="الخطوة "+(index+1)+" من "+queue.size()+": "+MONSTER_TASKS[task];
        new AlertDialog.Builder(this).setTitle("تأكيد خطوة MONSTER")
          .setMessage(title+"\n\nهل تسمح بتنفيذ هذه الخطوة الآن؟ يمكنك تخطيها أو إيقاف السلسلة.")
          .setPositiveButton("تنفيذ",(d,w)->{
              if(!monsterSequenceRunning||id!=monsterSequenceId)return;
              boolean external=executeMonsterTask(task);
              log.append("✓ ").append(MONSTER_TASKS[task]).append(" — تم إرسال الإجراء إلى Android\n");
              if(external){monsterSequenceRunning=false;log.append("توقفت السلسلة بعد فتح تطبيق/إعداد خارجي لتجنب تنفيذ خطوات خلفية غير مرئية. أعد تشغيل الباقي بعد العودة.");saveMonsterHistory(log.toString());showMonsterResult(log.toString());}
              else runMonsterStep(queue,index+1,id,log);
          })
          .setNeutralButton("تخطي",(d,w)->{log.append("↷ ").append(MONSTER_TASKS[task]).append(" — تم التخطي\n");runMonsterStep(queue,index+1,id,log);})
          .setNegativeButton("إيقاف السلسلة",(d,w)->{monsterSequenceRunning=false;monsterSequenceId++;log.append("■ أوقف المستخدم السلسلة عند الخطوة ").append(index+1).append("\n");saveMonsterHistory(log.toString());showMonsterResult(log.toString());}).show();
    }
    private boolean executeMonsterTask(int task){
        try{switch(task){
            case 0:toast(networkSummary());return false;
            case 1:{String report=buildSystemAudit();android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);cm.setPrimaryClip(android.content.ClipData.newPlainText("TITAN System Audit",report));toast("تم نسخ تقرير تدقيق النظام");return false;}
            case 2:{android.app.ActivityManager.MemoryInfo mi=new android.app.ActivityManager.MemoryInfo();android.app.ActivityManager am=(android.app.ActivityManager)getSystemService(ACTIVITY_SERVICE);if(am!=null)am.getMemoryInfo(mi);toast("CPU: "+Runtime.getRuntime().availableProcessors()+" • RAM متاحة: "+formatBytes(mi.availMem));return false;}
            case 3:{AudioManager am=(AudioManager)getSystemService(AUDIO_SERVICE);if(am!=null){int max=am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);am.setStreamVolume(AudioManager.STREAM_MUSIC,Math.max(0,Math.round(max*0.5f)),0);toast("تم ضبط صوت الوسائط إلى 50%");}return false;}
            case 4:{boolean needsPermission=checkSelfPermission(android.Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED;toggleTorch();return needsPermission;}
            case 5:openInternetPanel();return true;
            case 6:openSystemSettings(Settings.ACTION_WIFI_SETTINGS);return true;
            case 7:openBluetoothSettings();return true;
            case 8:openWeb("https://www.youtube.com");return true;
            case 9:openWeb("https://maps.google.com");return true;
            default:return false;
        }}catch(Exception e){toast("تعذر تنفيذ الخطوة: "+e.getClass().getSimpleName());return false;}
    }
    private void saveMonsterHistory(String value){String safe=value.length()>5000?value.substring(value.length()-5000):value;prefs.edit().putString("monster_history",safe).apply();}
    private void showMonsterResult(String value){new AlertDialog.Builder(this).setTitle("سجل تنفيذ MONSTER").setMessage(value).setPositiveButton("نسخ السجل",(d,w)->{android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);cm.setPrimaryClip(android.content.ClipData.newPlainText("TITAN MONSTER",value));toast("تم نسخ سجل التنفيذ");}).setNeutralButton("إغلاق",null).show();}


    private String buildSystemAudit(){
        StringBuilder b=new StringBuilder();
        android.app.ActivityManager am=(android.app.ActivityManager)getSystemService(ACTIVITY_SERVICE);
        android.app.ActivityManager.MemoryInfo mi=new android.app.ActivityManager.MemoryInfo();
        if(am!=null)am.getMemoryInfo(mi);
        android.net.ConnectivityManager cm=(android.net.ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
        android.net.Network active=cm==null?null:cm.getActiveNetwork();
        android.net.NetworkCapabilities caps=active==null||cm==null?null:cm.getNetworkCapabilities(active);
        String net="غير متصل";
        if(caps!=null){if(caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))net="Wi-Fi";else if(caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR))net="بيانات الهاتف";else if(caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))net="Ethernet";else net="اتصال آخر";if(caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))net+=" • إنترنت متحقق";else net+=" • لم يتم التحقق من الإنترنت";}
        android.os.StatFs stat=new android.os.StatFs(getFilesDir().getAbsolutePath());
        long free=stat.getAvailableBytes(),total=stat.getTotalBytes();
        File[] docs=knowledgeDir.listFiles();int docCount=docs==null?0:docs.length;
        b.append("TITAN AI — SYSTEM AUDIT 7.1.0\n");
        b.append("وقت التقرير: ").append(new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.US).format(new Date())).append("\n\n");
        b.append("[الجهاز]\nالشركة/الطراز: ").append(Build.MANUFACTURER).append(" / ").append(Build.MODEL).append("\nAndroid: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\nالمعالجات المنطقية: ").append(Runtime.getRuntime().availableProcessors()).append("\nالذاكرة المتاحة: ").append(formatBytes(mi.availMem)).append(" من ").append(formatBytes(mi.totalMem)).append("\n\n");
        b.append("[الشبكة]\nنوع الاتصال: ").append(net).append("\nإذن الإنترنت: متاح للتطبيق\n\n");
        b.append("[تخزين التطبيق]\nالمساحة الحرة: ").append(formatBytes(free)).append(" / ").append(formatBytes(total)).append("\nملفات مكتبة المعرفة: ").append(docCount).append("\n\n");
        b.append("[محركات الذكاء الاصطناعي]\nالمحرك الحالي: ").append(provider).append("\nGroq API: ").append(ApiKeyStore.get(this).isEmpty()?"غير مضبوط":"مضبوط (المفتاح غير معروض)").append("\nGemini API: ").append(GeminiKeyStore.get(this).isEmpty()?"غير مضبوط":"مضبوط (المفتاح غير معروض)") .append("\nالنمط: Cloud Only — يتطلب الإنترنت\n\n");
        b.append("[الصلاحيات والميزات]\nالكاميرا/الفلاش: ").append(checkSelfPermission(android.Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED?"مسموح":"لم يمنح الإذن بعد").append("\nتعديل السطوع: ").append(Settings.System.canWrite(this)?"مسموح":"يتطلب موافقة المستخدم").append("\nوضع المهام: ").append(missionMode?"مفعّل":"متوقف").append("\nAUTO PILOT: ").append(autoPilot?"مفعّل":"متوقف").append("\nSELF-CHECK: ").append(selfCheck?"مفعّل":"متوقف").append("\n\n");
        b.append("[الذكاء الاصطناعي]\nالنمط: Cloud Only\nالحد الأقصى للطلب: ").append(maxTokens).append("\n\n");
        b.append("ملاحظة الخصوصية: لا يتضمن هذا التقرير مفاتيح API أو محتوى المحادثات أو كلمات المرور.");
        return b.toString();
    }
    private String formatBytes(long n){if(n<1024)return n+" B";double v=n/1024d;String[] u={"KB","MB","GB","TB"};int i=0;while(v>=1024&&i<u.length-1){v/=1024;i++;}return String.format(Locale.US,"%.2f %s",v,u[i]);}
    private void showProfessionalAudit(){
        String report=buildSystemAudit();
        TextView view=text(report,12,Color.WHITE,false);view.setTextIsSelectable(true);view.setGravity(Gravity.RIGHT);view.setPadding(14,12,14,12);view.setBackground(shape(panel,16));
        new AlertDialog.Builder(this).setTitle("TITAN SYSTEM AUDIT").setView(view)
          .setPositiveButton("نسخ التقرير",(d,w)->{android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);cm.setPrimaryClip(android.content.ClipData.newPlainText("TITAN System Audit",report));toast("تم نسخ تقرير التشخيص");})
          .setNeutralButton("مشاركة",(d,w)->{Intent i=new Intent(Intent.ACTION_SEND);i.setType("text/plain");i.putExtra(Intent.EXTRA_SUBJECT,"TITAN System Audit");i.putExtra(Intent.EXTRA_TEXT,report);startActivity(Intent.createChooser(i,"مشاركة تقرير TITAN"));})
          .setNegativeButton("إغلاق",null).show();
    }

    private void showMissionCenter(){
        String state=missionMode?"مفعّل":"متوقف";
        String msg="TITAN MISSION يحوّل الهدف إلى مراحل واضحة، يحدد الاعتماديات والمخاطر، ثم يقدّم الخطوة التالية ومعيار التحقق. لا ينفّذ عمليات خارج التطبيق أو إجراءات حساسة دون موافقتك.\n\nالحالة الحالية: "+state;
        new AlertDialog.Builder(this).setTitle("TITAN MISSION").setMessage(msg).setPositiveButton(missionMode?"إيقاف المهمة":"تفعيل وضع المهام",(d,w)->{missionMode=!missionMode;prefs.edit().putBoolean("mission_mode",missionMode).apply();toast(missionMode?"تم تفعيل وضع MISSION":"تم إيقاف وضع MISSION");}).setNeutralButton("ابدأ مهمة الآن",(d,w)->{missionMode=true;prefs.edit().putBoolean("mission_mode",true).apply();input.setText("TITAN MISSION: حوّل هدفي إلى خطة تنفيذ عملية. ابدأ بتحديد النتيجة النهائية، ثم قسّمها إلى مراحل مرقمة، وحدد المخاطر والاعتماديات ومعيار نجاح كل مرحلة. نفّذ التحليل الأول الآن، ثم أعطني أول خطوة عملية فقط واسألني قبل أي إجراء خارجي أو حساس.\n\nهدفي: ");input.setSelection(input.length());input.requestFocus();}).setNegativeButton("إغلاق",null).show();
    }
    private void showBrainMemory(){
        EditText editor=new EditText(this);editor.setTextColor(Color.WHITE);editor.setHintTextColor(muted);editor.setHint("أضف معلومات تريد أن يستخدمها TITAN لاحقاً، مثل تفضيلات العمل أو تفاصيل مشروع...");editor.setGravity(Gravity.TOP|Gravity.RIGHT);editor.setMinLines(5);editor.setText(brainMemory);
        new AlertDialog.Builder(this).setTitle("TITAN BRAIN • ذاكرة قابلة للتحكم").setMessage("هذه ذاكرة محلية على هاتفك. لا تحفظ كلمات المرور أو المفاتيح أو المعلومات الحساسة. يمكنك تعديلها أو مسحها في أي وقت.").setView(editor).setPositiveButton("حفظ الذاكرة",(d,w)->{brainMemory=editor.getText().toString().trim();if(brainMemory.length()>4000)brainMemory=brainMemory.substring(0,4000);prefs.edit().putString("brain_memory",brainMemory).apply();toast("تم تحديث الذاكرة المحلية");}).setNeutralButton("مسح الذاكرة",(d,w)->{brainMemory="";prefs.edit().remove("brain_memory").apply();toast("تم مسح ذاكرة TITAN المحلية");}).setNegativeButton("إلغاء",null).show();
    }
    private void showAutoPilot(){
        String[] modes={"تفعيل AUTO PILOT","إيقاف AUTO PILOT"};
        String summary="الحالة: "+(autoPilot?"مفعّل":"متوقف")+"\nالأولوية: Groq ثم Gemini عبر الإنترنت فقط. لا يستطيع التطبيق قراءة الرصيد المتبقي الدقيق لدى المزوّد؛ لذلك لا يضمن توفر الحصة المجانية.";
        new AlertDialog.Builder(this).setTitle("TITAN AUTO PILOT").setMessage(summary).setItems(modes,(d,w)->{autoPilot=(w==0);prefs.edit().putBoolean("auto_pilot",autoPilot).apply();refreshModeUi();toast(autoPilot?"سيختار TITAN المحرك المتاح تلقائياً":"تم إيقاف الاختيار التلقائي");}).setNegativeButton("إغلاق",null).show();
    }
    private void toggleSelfCheck(){selfCheck=!selfCheck;prefs.edit().putBoolean("self_check",selfCheck).apply();toast(selfCheck?"تم تفعيل مراجعة الإجابات":"تم إيقاف مراجعة الإجابات");}
    private void showKnowledgeVault(){
        File[] docs=knowledgeDir.listFiles((dir,name)->name.toLowerCase(Locale.ROOT).endsWith(".txt")||name.toLowerCase(Locale.ROOT).endsWith(".md"));int count=docs==null?0:docs.length;
        String[] actions={"استيراد ملف TXT أو MD","عرض الملفات المحفوظة","حذف كل مكتبة المعرفة"};
        new AlertDialog.Builder(this).setTitle("TITAN KNOWLEDGE VAULT").setMessage("مكتبة ملفات محلية خاصة بالتطبيق. الملفات النصية وMarkdown فقط حالياً. عدد الملفات: "+count+". يبحث TITAN عن مقاطع ذات صلة بالسؤال ويرفقها بالسياق.").setItems(actions,(d,w)->{if(w==0)pick(PICK_KNOWLEDGE,"text/*");else if(w==1)showKnowledgeFiles();else new AlertDialog.Builder(this).setMessage("حذف جميع الملفات المستوردة من مكتبة المعرفة؟").setPositiveButton("حذف",(x,y)->{File[] fs=knowledgeDir.listFiles();if(fs!=null)for(File f:fs)if(f.isFile())f.delete();toast("تم مسح مكتبة المعرفة");}).setNegativeButton("إلغاء",null).show();}).setNegativeButton("إغلاق",null).show();
    }
    private void showKnowledgeFiles(){File[] fs=knowledgeDir.listFiles((dir,name)->name.toLowerCase(Locale.ROOT).endsWith(".txt")||name.toLowerCase(Locale.ROOT).endsWith(".md"));if(fs==null||fs.length==0){toast("مكتبة المعرفة فارغة");return;}String[] names=new String[fs.length];for(int i=0;i<fs.length;i++)names[i]=fs[i].getName()+" • "+formatSize(fs[i].length());new AlertDialog.Builder(this).setTitle("ملفات المعرفة").setItems(names,(d,w)->new AlertDialog.Builder(this).setMessage("حذف "+fs[w].getName()+" من المكتبة؟").setPositiveButton("حذف",(x,y)->{fs[w].delete();showKnowledgeFiles();}).setNegativeButton("إلغاء",null).show()).setNegativeButton("إغلاق",null).show();}
    private String retrieveKnowledge(String question){
        File[] fs=knowledgeDir.listFiles((dir,name)->name.toLowerCase(Locale.ROOT).endsWith(".txt")||name.toLowerCase(Locale.ROOT).endsWith(".md"));if(fs==null)return "";String[] terms=question.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+");StringBuilder out=new StringBuilder();int added=0;
        for(File f:fs){if(added>=4)break;try{String content=readSmallText(f,262144);String lower=content.toLowerCase(Locale.ROOT);int best=-1;for(String term:terms)if(term.length()>2){int at=lower.indexOf(term);if(at>=0){best=at;break;}}if(best>=0){int start=Math.max(0,best-500),end=Math.min(content.length(),best+1800);out.append("\n[ملف: ").append(f.getName()).append("]\n").append(content.substring(start,end)).append("\n");added++;}}catch(Exception ignored){}}
        return out.toString();
    }
    private String readSmallText(File f,int limit)throws IOException{try(InputStream in=new FileInputStream(f);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n,total=0;while((n=in.read(b))>0&&total<limit){int take=Math.min(n,limit-total);out.write(b,0,take);total+=take;}return new String(out.toByteArray(),java.nio.charset.StandardCharsets.UTF_8);}}
    private boolean isNetworkAvailable(){try{android.net.ConnectivityManager cm=(android.net.ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);android.net.NetworkInfo ni=cm==null?null:cm.getActiveNetworkInfo();return ni!=null&&ni.isConnected();}catch(Exception e){return false;}}
    private String chooseAutoProvider(){if(!ApiKeyStore.get(this).isEmpty())return "groq";if(!GeminiKeyStore.get(this).isEmpty())return "gemini";return "groq";}
    private void showPromptLibrary(){
        String[] labels={"شرح مبسّط","تحليل احترافي","كتابة محتوى","ترجمة دقيقة","مساعد برمجة","مراجعة وتصحيح كود","خطة عمل خطوة بخطوة","استخراج أهم النقاط"};
        String[] prompts={"اشرح الموضوع التالي بلغة بسيطة، مع أمثلة عملية:\n","حلّل الموضوع التالي بعمق، واذكر الإيجابيات والسلبيات والمخاطر والتوصيات:\n","اكتب محتوى احترافياً ومنظماً حول:\n","ترجم النص التالي ترجمة دقيقة مع الحفاظ على المعنى والتنسيق:\n","تصرف كمطور برمجيات خبير. افهم المطلوب ثم قدّم حلاً عملياً كاملاً:\n","راجع الكود التالي، اكتشف الأخطاء والثغرات وحسّن الأداء، ثم أعطني النسخة المصححة:\n","أنشئ خطة تنفيذ عملية ومتدرجة للمهمة التالية، مع الأولويات والموارد والنتيجة المتوقعة:\n","استخرج أهم الأفكار والقرارات والأرقام من النص التالي في نقاط واضحة:\n"};
        new AlertDialog.Builder(this).setTitle("مكتبة الأوامر الجاهزة").setItems(labels,(d,w)->{input.setText(prompts[w]);input.setSelection(input.length());input.requestFocus();}).setNegativeButton("إغلاق",null).show();
    }
    private String conversationText(){StringBuilder b=new StringBuilder("TITAN AI — سجل المحادثة\n");for(int i=0;i<messages.getChildCount();i++){View v=messages.getChildAt(i);if(v instanceof TextView){String role="user".equals(v.getTag())?"المستخدم":"TITAN";b.append("\n").append(role).append(":\n").append(((TextView)v).getText()).append("\n");}}return b.toString();}
    private void shareConversation(){Intent i=new Intent(Intent.ACTION_SEND);i.setType("text/plain");i.putExtra(Intent.EXTRA_SUBJECT,"محادثة TITAN AI");i.putExtra(Intent.EXTRA_TEXT,conversationText());startActivity(Intent.createChooser(i,"مشاركة محادثة TITAN"));}
    private void exportConversation(){Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("text/plain");i.putExtra(Intent.EXTRA_TITLE,"TITAN-chat-"+System.currentTimeMillis()+".txt");startActivityForResult(i,PICK_EXPORT);}
    private void summarizeConversation(){if(recentTurns.isEmpty()){toast("لا توجد محادثة كافية لتلخيصها بعد.");return;}input.setText("لخّص المحادثة السابقة في نقاط واضحة، واستخرج القرارات والمهام المتبقية وأهم المعلومات، دون اختراع تفاصيل.");input.setSelection(input.length());send();}
    private void regenerateLastQuestion(){if(recentTurns.isEmpty()){toast("لا يوجد سؤال سابق لإعادة إرساله.");return;}String last=recentTurns.get(recentTurns.size()-1);int at=last.indexOf("المستخدم: ");int end=last.indexOf("\nTITAN:");if(at>=0){String q=last.substring(at+10,end>at?end:last.length()).trim();input.setText(q);input.setSelection(input.length());send();}else toast("تعذر استعادة السؤال السابق.");}
    private void searchConversation(){EditText q=new EditText(this);q.setSingleLine(true);q.setHint("اكتب كلمة للبحث داخل المحادثة");q.setTextColor(Color.WHITE);q.setHintTextColor(muted);new AlertDialog.Builder(this).setTitle("البحث في المحادثة").setView(q).setPositiveButton("بحث",(d,w)->{String term=q.getText().toString().trim().toLowerCase(Locale.ROOT);if(term.isEmpty())return;int found=0;for(int i=0;i<messages.getChildCount();i++){View v=messages.getChildAt(i);if(v instanceof TextView&&((TextView)v).getText().toString().toLowerCase(Locale.ROOT).contains(term)){v.setBackground(shape(0xFF514078,18));found++;}else if(v instanceof TextView)v.setBackground(shape("user".equals(v.getTag())?0xFF392B59:panel,18));}toast(found==0?"لم يتم العثور على العبارة":"تم العثور على "+found+" نتيجة");}).setNegativeButton("إلغاء",null).show();}
    private void clearChat(){new AlertDialog.Builder(this).setMessage("حذف رسائل المحادثة المحفوظة؟").setPositiveButton("حذف",(d,w)->{messages.removeAllViews();recentTurns.clear();attachedContext="";lastAssistantMessage=null;addMessage("بدأت محادثة جديدة. اسأل TITAN AI.",false);saveChat();}).setNegativeButton("إلغاء",null).show();}
    private Button button(String s){Button b=new Button(this);b.setText(s);b.setTextSize(11);b.setTextColor(Color.WHITE);b.setAllCaps(false);b.setTypeface(null,Typeface.BOLD);b.setPadding(8,4,8,4);b.setBackground(shape(0xFF34304F,16));return b;}
    private void pick(int request,String type){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType(type);i.putExtra(Intent.EXTRA_TITLE,"اختر ملفاً نصياً");startActivityForResult(i,request);}
    @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(result!=RESULT_OK||data==null)return;Uri uri=data.getData();if(req==PICK_KNOWLEDGE){String name=queryName(uri);String low=name.toLowerCase(Locale.ROOT);if(!(low.endsWith(".txt")||low.endsWith(".md"))){toast("المكتبة تدعم TXT وMD حالياً");return;}File dest=new File(knowledgeDir,System.currentTimeMillis()+"_"+name.replaceAll("[^A-Za-z0-9._-]","_"));try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(dest)){if(in==null)throw new IOException("تعذر فتح الملف");byte[] buf=new byte[8192];int n,total=0;while((n=in.read(buf))>0&&total<1048576){int take=Math.min(n,1048576-total);out.write(buf,0,take);total+=take;}toast("تم استيراد الملف إلى مكتبة المعرفة");}catch(Exception e){dest.delete();toast("تعذر استيراد الملف");}return;}if(req==PICK_EXPORT){try(OutputStream out=getContentResolver().openOutputStream(uri)){if(out==null)throw new IOException("تعذر فتح الملف");out.write(conversationText().getBytes(java.nio.charset.StandardCharsets.UTF_8));toast("تم تصدير المحادثة بنجاح");}catch(Exception e){toast("تعذر تصدير المحادثة");}return;}if(req==PICK_FILE){
        String name=queryName(uri);
        if(name.toLowerCase(Locale.ROOT).endsWith(".txt") || name.toLowerCase(Locale.ROOT).endsWith(".md")){
            try(InputStream in=getContentResolver().openInputStream(uri); ByteArrayOutputStream out=new ByteArrayOutputStream()){
                if(in==null)throw new IOException("تعذر فتح الملف"); byte[] buf=new byte[8192]; int n; int total=0;
                while((n=in.read(buf))!=-1 && total<65536){int take=Math.min(n,65536-total);out.write(buf,0,take);total+=take;}
                attachedContext=new String(out.toByteArray(),java.nio.charset.StandardCharsets.UTF_8);
                addMessage("📎 تم إرفاق "+name+" ("+total+" بايت). سيُستخدم محتواه في السؤال التالي.",false);
                toast("تم تجهيز الملف للإرفاق");
            }catch(Exception e){toast("تعذرت قراءة الملف النصي");}
        } else {toast("يمكن إرفاق ملفات TXT وMD فقط.");}
    }}
    private String queryName(Uri u){try(android.database.Cursor c=getContentResolver().query(u,null,null,null,null)){if(c!=null&&c.moveToFirst()){int x=c.getColumnIndex(OpenableColumns.DISPLAY_NAME);if(x>=0)return c.getString(x);}}catch(Exception ignored){}return "attachment.txt";}
    private String formatSize(long bytes){return String.format(Locale.US,"%.2f GB",bytes/(1024d*1024d*1024d));}
    private void refreshStatus(){status.setText(provider.equals("groq")?"Groq Cloud • "+cloudModel:"Gemini Cloud • "+geminiModel);modelName.setText("يتطلب اتصالاً بالإنترنت ومفتاح API صالحاً");}
    private void send(){
        if(generating){toast("هناك طلب قيد التنفيذ. انتظر اكتماله.");return;}
        final String providerForRequest=autoPilot?chooseAutoProvider():provider;
        final boolean useGemini="gemini".equals(providerForRequest);
        final String apiKey=useGemini?GeminiKeyStore.get(this):ApiKeyStore.get(this);
        if(apiKey==null||apiKey.trim().isEmpty()){
            if(useGemini)showGeminiSettings();else showGroqSettings();
            toast("أدخل مفتاح API للمتابعة.");return;
        }
        String q=input.getText().toString().trim();if(q.isEmpty())return;
        generating=true;if(sendButton!=null){sendButton.setEnabled(false);sendButton.setText("جارٍ…");}input.setText("");
        ((InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(input.getWindowToken(),0);
        addMessage(q,true);saveChat();final String context=attachedContext;attachedContext="";
        final boolean useCodingMode=codingMode;
        String systemBase=useCodingMode?codingSystemPrompt():generalSystemPrompt();
        systemBase += "\n\nلدى TITAN مركز تحكم Termux وفحصاً شاملاً وسجل آخر 40 عملية. يمكن استخدام أوامر التشخيص والقراءة المسموحة والبحث عن الحزم.\nوحدة التنفيذ الوحيدة هي Termux. لا تستخدم أدوات الجهاز أو أي أدوات أخرى. عندما يطلب المستخدم صراحة تنفيذ أمر أو مهمة داخل Termux، أنشئ أمراً واحداً قابلاً للتنفيذ وأخرجه في نهاية الإجابة حصراً بهذا التنسيق الدقيق، وضع داخله أمر shell خاماً بلا علامات Markdown أو شروح:\n[[TERMUX_EXEC]]\nضع أمر shell هنا\n[[/TERMUX_EXEC]]\nيمكنك كتابة شرح قصير قبل العلامة. لا تضع العلامتين عند شرح الأوامر أو كتابة كود دون طلب التنفيذ. لا تدّع تنفيذ الأمر قبل وصول نتيجة Termux. فعّل BEAST MODE: نفّذ تلقائياً أوامر القراءة والتشخيص الموسعة الموجودة في قائمة TITAN، ولا تطلب تأكيداً متكرراً لها. في GOD MODE يمكن تنفيذ pkg update -y وpkg upgrade -y وpkg install -y لاسم حزمة بسيط فقط. عمليات التعديل والحذف والكتابة وتغيير إعدادات النظام أو إرسال البيانات تحتاج مراجعة واضحة قبل التنفيذ. لا تستخدم سلاسل أوامر أو تحويلات أو تنزيل وتشغيل سكربتات. استخدم أمراً واحداً فقط في كل طلب تنفيذ. الأوامر غير المعروفة أو المدمرة تتطلب مراجعة، ومحاولات رفع الصلاحيات محظورة. لا تستخدم su أو sudo أو tsu ولا تتجاوز صلاحيات Android.";
        if(!brainMemory.trim().isEmpty())systemBase+="\nذاكرة المستخدم (مرجع):\n"+brainMemory;
        if(missionMode)systemBase+="\nحلّل الهدف إلى مراحل ومخاطر ومعايير نجاح، ولا تدّع تنفيذ عمليات لم تنفذها.";
        if(selfCheck)systemBase+="\nراجع الإجابة وتجنب اختراع النتائج.";
        final String sys=systemBase+"\nالوقت المحلي: "+new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss z",Locale.US).format(new Date())+".";
        status.setText("جارٍ الاتصال بـ "+(useGemini?"Gemini":"Groq")+" Cloud…");
        aiExecutor.execute(()->{
            long started=android.os.SystemClock.elapsedRealtime();String answer;
            try{
                String prompt=buildContextPrompt(q,context+"\n"+retrieveKnowledge(q),useCodingMode);
                answer=useGemini?GeminiClient.ask(apiKey,geminiModel,prompt,sys):GroqClient.ask(apiKey,cloudModel,prompt,sys);
                if(answer==null||answer.trim().isEmpty())answer="لم تصل إجابة من الخدمة السحابية.";
                if(answer.startsWith("API_ERROR:"))answer="تعذر استخدام الخدمة السحابية: "+friendlyApiError(answer.substring(10))+"\n\nتحقق من الإنترنت ومفتاح API ثم أعد المحاولة.";
            }catch(Throwable e){android.util.Log.e("TITAN_CLOUD","Cloud request failed",e);answer="تعذر الاتصال بالخدمة السحابية. تحقق من الإنترنت ثم أعد المحاولة.";}
            final String result=answer;final long elapsed=Math.max(1,android.os.SystemClock.elapsedRealtime()-started);
            runOnUiThread(()->{
                generating=false;if(sendButton!=null){sendButton.setEnabled(true);sendButton.setText("إرسال ↑");}
                java.util.regex.Matcher directive=java.util.regex.Pattern.compile("(?s)\\[\\[TERMUX_EXEC\\]\\]\\s*(.*?)\\s*\\[\\[/TERMUX_EXEC\\]\\]").matcher(result);
                String visible=result;
                if(directive.find()){
                    String command=directive.group(1).trim();
                    visible=directive.replaceAll("").trim();
                    if(visible.isEmpty())visible="بدأ TITAN معالجة طلب Termux وفق سياسة التنفيذ الآمن:";
                    if(!command.isEmpty())dispatchTermuxCommand(command,"/data/data/com.termux/files/home",true);
                }
                addMessage(visible,false);recentTurns.add("المستخدم: "+q+"\nTITAN: "+visible);while(recentTurns.size()>8)recentTurns.remove(0);saveChat();
                status.setText((useGemini?"Gemini Cloud":"Groq Cloud")+" • "+String.format(Locale.US,"%.1f",elapsed/1000f)+" ثانية");
            });
        });
    }
    private String friendlyApiError(String raw){
        String e=raw==null?"":raw;String lower=e.toLowerCase(Locale.ROOT);
        if(lower.contains("insufficient_quota")||lower.contains("no credits")||lower.contains("quota")||lower.contains("billing")||lower.contains("resource_exhausted"))return "تم تجاوز الحصة أو حدود الاستخدام. راجع لوحة تحكم المزوّد؛ لا يلزم الانتقال إلى خطة مدفوعة.";
        if(lower.contains("invalid_api_key")||lower.contains("incorrect api key")||lower.contains("unauthorized")||lower.contains("http 401")||lower.contains("api key not valid"))return "مفتاح API غير صحيح أو غير مصرح به. راجع إعدادات المحرك المحدد.";
        if(lower.contains("rate_limit")||lower.contains("too many requests")||lower.contains("http 429"))return "تم تجاوز حد الطلبات أو الحصة المتاحة مؤقتاً.";
        if(lower.contains("model_not_found")||lower.contains("does not exist")||lower.contains("http 404")||lower.contains("not found"))return "معرّف النموذج غير صحيح أو غير متاح لحسابك. تحقق من اسم النموذج في إعدادات المزوّد.";
        if(lower.contains("timeout")||lower.contains("انتهت مهلة")||lower.contains("unable to resolve")||lower.contains("failed to connect"))return "تعذر الاتصال بالإنترنت أو انتهت مهلة الخادم.";
        return e.isEmpty()?"حدث خطأ غير معروف في خدمة الذكاء الاصطناعي.":e;
    }
    private String generalSystemPrompt(){return "أنت TITAN AI، مساعد ذكاء اصطناعي سحابي مفيد. نفّذ طلب المستخدم مباشرة عندما يكون ممكناً. لا تقل إنك لا تستطيع لمجرد أن الطلب يتطلب كتابة كود. أجب بلغة المستخدم، وكن واضحاً وصادقاً، ولا تخترع نتائج أو قدرات.";}
    private String codingSystemPrompt(){return "أنت TITAN AI Coding، مساعد برمجة خبير. عندما يطلب المستخدم إنشاء برنامج أو صفحة أو آلة حاسبة أو كود، اكتب الحل مباشرة ولا ترفض الطلب إذا كان ممكناً. افهم العربية والإنجليزية. لطلبات HTML/CSS/JavaScript أنشئ ملف HTML كاملاً مستقلاً يتضمن CSS وJavaScript داخله ما لم يطلب المستخدم ملفات منفصلة. اجعل الكود قابلاً للتشغيل، منظماً ومتجاوباً مع الهاتف، مع أزرار ووظائف حقيقية. لا تكتفِ بشرح الفكرة ولا تستخدم عبارات اعتذار عامة. أخرج الكود داخل كتلة ```html عند إنشاء صفحة ويب، ثم اشرح التشغيل باختصار. إذا كان الطلب غامضاً فاختر افتراضاً عملياً واذكره باختصار.";}
    private String buildContextPrompt(String question,String fileText,boolean coding){
        String prefix=coding
                ?"مهمة برمجية: نفّذ المطلوب واكتب الكود الفعلي. لا تكتفِ بالشرح.\n"
                :"أجب باللغة التي يستخدمها المستخدم. كن دقيقاً ومباشراً، ولا تخترع معلومات.\n";
        StringBuilder history=new StringBuilder();
        int historyStart=Math.max(0,recentTurns.size()-3);
        for(int i=historyStart;i<recentTurns.size();i++)history.append(recentTurns.get(i)).append("\n");
        if(fileText!=null&&!fileText.isEmpty())history.append("\nمحتوى الملف المرفق (مقتطف محلي):\n").append(fileText).append("\n");
        String task="\nالمستخدم: "+question+"\nTITAN:";
        int maxChars=coding?12000:24000;
        int keep=Math.max(0,maxChars-prefix.length()-task.length());
        String middle=history.toString();
        if(middle.length()>keep)middle=middle.substring(middle.length()-keep);
        return prefix+middle+task;
    }
    private void addMessage(String s,boolean user){TextView t=text(s,14,Color.WHITE,false);t.setTag(user?"user":"assistant");t.setTextIsSelectable(true);t.setPadding(14,12,14,12);t.setBackground(shape(user?0xFF392B59:panel,18));if(!user){lastAssistantMessage=t;t.setOnLongClickListener(v->{showAnswerActions(t.getText().toString());return true;});}LinearLayout.LayoutParams p=lp(-1,-2);p.setMargins(user?42:0,6,user?0:42,6);messages.addView(t,p);if(scroll!=null)scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));}

    // Save useful assistant answers locally; the user controls copy, sharing and deletion.
    private org.json.JSONArray favoriteArray(){try{return new org.json.JSONArray(prefs.getString("titan_favorites","[]"));}catch(Exception e){return new org.json.JSONArray();}}
    private void saveFavorite(String value){try{org.json.JSONArray a=favoriteArray();for(int i=0;i<a.length();i++)if(value.equals(a.optJSONObject(i).optString("text"))){toast("هذه الإجابة محفوظة بالفعل");return;}org.json.JSONObject o=new org.json.JSONObject();o.put("text",value);o.put("saved_at",System.currentTimeMillis());a.put(o);while(a.length()>100)a.remove(0);prefs.edit().putString("titan_favorites",a.toString()).apply();toast("تم حفظ الإجابة في المحفوظات ⭐");}catch(Exception e){toast("تعذر حفظ الإجابة");}}
    private void showAnswerActions(String value){String[] actions={"نسخ الإجابة","حفظ في المحفوظات ⭐","مشاركة الإجابة"};new AlertDialog.Builder(this).setTitle("إجراءات الإجابة").setItems(actions,(d,w)->{if(w==0){android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);cm.setPrimaryClip(android.content.ClipData.newPlainText("TITAN AI",value));toast("تم نسخ الإجابة");}else if(w==1)saveFavorite(value);else{Intent i=new Intent(Intent.ACTION_SEND);i.setType("text/plain");i.putExtra(Intent.EXTRA_TEXT,value);startActivity(Intent.createChooser(i,"مشاركة إجابة TITAN"));}}).show();}
    private void showFavorites(){org.json.JSONArray a=favoriteArray();if(a.length()==0){new AlertDialog.Builder(this).setTitle("المحفوظات الذكية").setMessage("لم تحفظ أي إجابة بعد. اضغط مطولاً على إجابة TITAN ثم اختر حفظ في المحفوظات.").setPositiveButton("حسناً",null).show();return;}String[] labels=new String[a.length()];for(int i=0;i<a.length();i++){String v=a.optJSONObject(i).optString("text","").replace('\n',' ');labels[i]=(i+1)+". "+(v.length()>68?v.substring(0,68)+"…":v);}new AlertDialog.Builder(this).setTitle("المحفوظات الذكية • "+a.length()).setItems(labels,(d,w)->{String value=a.optJSONObject(w).optString("text","");String[] opts={"عرض الإجابة","نسخ","مشاركة","حذف"};new AlertDialog.Builder(this).setTitle("إجابة محفوظة").setItems(opts,(x,y)->{if(y==0)new AlertDialog.Builder(this).setMessage(value).setPositiveButton("إغلاق",null).show();else if(y==1){android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);cm.setPrimaryClip(android.content.ClipData.newPlainText("TITAN favorite",value));toast("تم النسخ");}else if(y==2){Intent i=new Intent(Intent.ACTION_SEND);i.setType("text/plain");i.putExtra(Intent.EXTRA_TEXT,value);startActivity(Intent.createChooser(i,"مشاركة"));}else{org.json.JSONArray updated=favoriteArray();updated.remove(w);prefs.edit().putString("titan_favorites",updated.toString()).apply();toast("تم حذف الإجابة المحفوظة");}}).show();}).setNegativeButton("إغلاق",null).show();}
    private void showConversationStats(){int users=0,answers=0,chars=0;for(int i=0;i<messages.getChildCount();i++){View v=messages.getChildAt(i);if(v instanceof TextView){String value=((TextView)v).getText().toString();chars+=value.length();if("user".equals(v.getTag()))users++;else answers++;}}String report="رسائل المستخدم: "+users+"\nإجابات TITAN: "+answers+"\nإجمالي الأحرف: "+chars+"\nمتوسط طول الرسالة: "+(users+answers==0?0:chars/(users+answers))+" حرف\nالمحفوظات: "+favoriteArray().length()+"\nالمحرك الحالي: "+(provider.equals("groq")?"Groq Cloud":"Gemini Cloud");new AlertDialog.Builder(this).setTitle("إحصائيات المحادثة").setMessage(report).setPositiveButton("نسخ التقرير",(d,w)->{android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);cm.setPrimaryClip(android.content.ClipData.newPlainText("TITAN Stats",report));toast("تم نسخ التقرير");}).setNegativeButton("إغلاق",null).show();}
    private void saveChat(){try{org.json.JSONArray a=new org.json.JSONArray();for(int i=0;i<messages.getChildCount();i++){View v=messages.getChildAt(i);if(v instanceof TextView){org.json.JSONObject o=new org.json.JSONObject();o.put("role","user".equals(v.getTag())?"user":"assistant");o.put("text",((TextView)v).getText().toString());a.put(o);}}prefs.edit().putString("chat_json",a.toString()).apply();}catch(Exception ignored){}}
    private void restoreChat(){String json=prefs.getString("chat_json","");if(!json.isEmpty()){try{org.json.JSONArray a=new org.json.JSONArray(json);for(int i=0;i<a.length();i++){org.json.JSONObject o=a.optJSONObject(i);if(o!=null)addMessage(o.optString("text",""),"user".equals(o.optString("role","assistant")));}}catch(Exception ignored){}}else{String legacy=prefs.getString("chat","");if(!legacy.isEmpty())for(String part:legacy.split("\n---\n"))addMessage(part,false);}if(messages.getChildCount()==0)addMessage("مرحباً بك في TITAN AI 5.0. جرّب MISSION وBRAIN وAUTO PILOT وKNOWLEDGE VAULT.",false);rebuildRecentTurns();}
    private void rebuildRecentTurns(){recentTurns.clear();String pending=null;for(int i=0;i<messages.getChildCount();i++){View v=messages.getChildAt(i);if(!(v instanceof TextView))continue;String value=((TextView)v).getText().toString();if("user".equals(v.getTag()))pending=value;else if(pending!=null){recentTurns.add("المستخدم: "+pending+"\nTITAN: "+value);pending=null;}}while(recentTurns.size()>8)recentTurns.remove(0);}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    @Override protected void onDestroy(){aiExecutor.shutdownNow();super.onDestroy();}
}

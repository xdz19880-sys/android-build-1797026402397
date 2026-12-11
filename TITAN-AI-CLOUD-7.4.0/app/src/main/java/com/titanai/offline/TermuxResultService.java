package com.titanai.offline;

import android.app.IntentService;
import android.content.Intent;
import android.os.Bundle;

/** Receives RUN_COMMAND results from Termux and stores a short local execution report. */
public class TermuxResultService extends IntentService {
    public static final String ACTION_RESULT = "com.titanai.offline.TERMUX_RESULT";
    public TermuxResultService() { super("TITAN-Termux-Results"); }

    @Override protected void onHandleIntent(Intent intent) {
        if (intent == null) return;
        Bundle result = intent.getBundleExtra("result");
        if (result == null) return;
        String stdout = result.getString("stdout", "");
        String stderr = result.getString("stderr", "");
        String error = result.getString("errmsg", "");
        int exit = result.getInt("exitCode", -1);
        int err = result.getInt("err", -1);
        String combined = (stdout == null ? "" : stdout);
        if (stderr != null && !stderr.isEmpty()) combined += "\n[stderr]\n" + stderr;
        if (error != null && !error.isEmpty()) combined += "\n[Termux API]\n" + error;
        if (combined.length() > 60000) combined = combined.substring(combined.length()-60000);
        String lower = combined.toLowerCase(java.util.Locale.ROOT);
        if (lower.contains("cannot bind netlink socket") || lower.contains("operation not permitted")) {
            combined += "\n\n[TITAN تشخيص تلقائي] رفض Android/Termux فتح netlink أو raw socket. هذا قيد صلاحيات للنظام وليس خطأ في صياغة الأمر. جرّب فحص TCP غير المميز مثل nmap -sT أو اكتشاف الأجهزة محلياً بـ nmap -sn على نطاق شبكتك الخاصة. لا يمكن للتطبيق منحه Root أو تجاوز حماية Android.";
        }
        if (lower.contains("/proc/net/dev") && lower.contains("permission denied")) {
            combined += "\n\n[TITAN تشخيص تلقائي] Android حجب قراءة /proc/net/dev. المخرجات محدودة؛ استخدم ip addr أو ip route أو termux-info كبدائل، ولا يحتاج هذا التحذير إلى Root.";
        }
        if (lower.contains("permission denied") && !lower.contains("/proc/net/dev") && !lower.contains("netlink")) {
            combined += "\n\n[TITAN تشخيص تلقائي] العملية لا تملك صلاحية الوصول المطلوبة. تحقق من صلاحية التطبيق/Termux والملف المستهدف؛ لن نحاول تجاوز عزل Android.";
        }
        getSharedPreferences("titan", MODE_PRIVATE).edit()
            .putString("termux_last_output", combined)
            .putInt("termux_last_exit", exit)
            .putInt("termux_last_error", err)
            .apply();
        long resultTime = System.currentTimeMillis();
        getSharedPreferences("titan", MODE_PRIVATE).edit().putLong("termux_last_time", resultTime).apply();
        Intent update = new Intent(ACTION_RESULT).setPackage(getPackageName());
        update.putExtra("output", combined).putExtra("exit", exit).putExtra("error", err).putExtra("time", resultTime);
        sendBroadcast(update);
    }
}

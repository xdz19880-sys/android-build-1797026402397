# TITAN 7.3.0 — Termux Bridge

- ربط TITAN بواجهة Termux الرسمية RUN_COMMAND.
- إرسال أوامر bash مع مجلد العمل.
- استقبال stdout وstderr ورمز الخروج عبر PendingIntent وTermuxResultService.
- شاشة مراجعة وموافقة قبل كل أمر.
- حظر أوامر مسح الأقراص/المسارات الأساسية المعروفة من واجهة التنفيذ.
- تعليمات إعداد RUN_COMMAND وallow-external-apps.

يتطلب Termux حديثاً (0.109 أو أحدث لاستلام النتائج)، ومنح إذن RUN_COMMAND يدوياً، وتفعيل allow-external-apps في termux.properties. الأوامر تعمل بصلاحيات Termux العادية ولا تمنح Root.

# TITAN AI 8.4.1 — BUILD FIX

- إصلاح خطأ Java `illegal escape character` في تعبير Regex الخاص بمسار Termux.
- تحديث versionCode إلى 36 وversionName إلى 8.4.1.
- الحفاظ على وظائف 8.4.0 Project Doctor والوكيل المستقل وبقية ملفات المشروع.

## التحقق
- تم التأكد من وجود الهروب الصحيح `\\.` في نص Java.
- تم فحص سلامة أرشيف ZIP بعد إنشائه.
- لم يتم إنشاء APK أو إجراء اختبار تشغيل على جهاز Android في هذه البيئة؛ يلزم تشغيل بناء Gradle للتحقق النهائي.

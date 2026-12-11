# TITAN AI 7.0.1 — إصلاح أخطاء البناء

تم إصلاح خطأين ظهرا في سجل GitHub Actions للإصدار 7.0.0:
1. إزالة المرجع غير الصحيح `Settings.Panel.ACTION_BLUETOOTH` واستخدام `Settings.ACTION_BLUETOOTH_SETTINGS` لفتح إعدادات Bluetooth الرسمية.
2. تصحيح نوع قائمة ملفات GGUF من `File[]` إلى `List<File>` بما يطابق القيمة التي تعيدها `modelFiles()`.

تم رفع الإصدار إلى 7.0.1 (versionCode 19).
لم يتم إجراء بناء Gradle كامل في بيئة التحرير؛ يجب تشغيل GitHub Actions للتحقق النهائي وإنتاج APK.

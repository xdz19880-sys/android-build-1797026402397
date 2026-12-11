# TITAN AI 7.6.0 — GOD MODE 9,999,999

## ما تغيّر
- إضافة GOD MODE محفوظ محلياً، مفعّل افتراضياً استجابة لطلب المستخدم بإلغاء التأكيد المتكرر.
- تنفيذ أوامر Termux التشخيصية المحددة تلقائياً.
- السماح تلقائياً بقائمة صيانة محدودة: `pkg update` و`pkg upgrade -y` و`pkg install -y <package>`، مع قبول اسم حزمة بسيط فقط.
- إضافة أوامر تشخيص بديلة: `ip -brief addr` و`ip -4 addr` و`ping -c 4` و`pkg search` و`termux-battery-status` و`termux-wifi-connectioninfo`.
- تشخيص أخطاء Netlink و`/proc/net/dev` و`command not found` في نتيجة المحادثة.
- منع سلاسل أوامر shell والتحويلات والتوسعات، ومنع أوامر المسح والتهيئة ورفع الصلاحيات.
- تبقى الأوامر خارج القائمة بحاجة إلى مراجعة، كما تبقى نوافذ أذونات Android النظامية بيد المستخدم.

## حدود معروفة
- لا يستطيع التطبيق تجاوز قيود Android أو منح Termux صلاحيات Root.
- نجاح تنفيذ الأوامر يتطلب تثبيت Termux، وتفعيل `allow-external-apps` في Termux، ومنح TITAN إذن `Run commands in Termux`.
- التطبيق Cloud Only؛ يتطلب مفتاح API صالحاً واتصالاً بالإنترنت لطلبات الذكاء الاصطناعي.

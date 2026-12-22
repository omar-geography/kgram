# kgram

تطبيق **kgram** هو عميل تيليجرام مخصّص لنظام Android مستنسخ ومطوّر عن مشروع [Telegyou](https://github.com/faermeng-design/Telegyou) (المبني بدوره على Telegram for Android).

- **معرّف الحزمة (Package ID):** `org.kgram.messenger` (يمكن تثبيته بجانب تطبيق Telegram الرسمي و Telegyou دون تعارض)
- **دعم العربية:** ترجمة عربية مدمجة لشاشات التعديل والإعدادات عبر `mod/i18n-ar.json` مع الإبقاء على اللغات الروسية والإنجليزية والأوكرانية
- **دعم الإضافات (Plugins):** يتضمن بناء `kgram + plugins` بالاعتماد على طبقة توافق Python/Chaquopy المستوحاة من [exteraGram](https://github.com/exteraSquad/exteraGram)

## أبرز المميزات

- **وضع الشبح (Ghost Mode):** إخفاء حالة الاتصال و«جاري الكتابة» وعدم إرسال تأكيدات القراءة وإخفاء مشاهدة القصص.
- **حفظ الرسائل المحذوفة وسجل التعديلات:** أرشيف للرسائل المحذوفة وعرض التعديلات السابقة.
- **تخصيص الواجهة والمظهر:** ألوان مخصصة، أنماط Material 3 Expressive / Black Glass، خطوط مخصصة (`TTF`/`OTF`/`TTC`)، أيقونات متعددة، ثلج وزينة أضواء.
- **السلاسل والمهام (Streaks & Quests):** تتبع أيام التواصل المتتالية والمهام والإحصائيات.
- **الشارات (Badges):** دعم الشارات المخصصة عبر `badges.json`.
- **تحويل الصوت إلى نص وبروكسي:** خيارات تحويل الصوت إلى نص وإدارة البروكسيات.
- **نظام الإضافات (Plugins):** تحميل إضافات `.plugin` / `.py` في نسخة `kgram + plugins`.

## بناء ملف APK عبر GitHub Actions

1. احصل على `APP_ID` و`APP_HASH` خاصين بك من [my.telegram.org](https://my.telegram.org).
2. داخل إعدادات مستودع **kgram** على GitHub، افتح:
   `Settings → Secrets and variables → Actions`
3. أضف السرّين:
   - `APP_ID` (رقم صحيح)
   - `APP_HASH` (النص السري)
4. افتح تبويب **Actions** وشغّل **Build kgram** (يبني النسخة القياسية + نسخة `kgram + plugins` بالتوازي).
5. بعد انتهاء البناء، نزّل ملفات الـ APK من قسم **Artifacts**:
   - `kgram-apk`
   - `kgram-plugins-apk`

## البناء المحلي

```bash
git submodule update --init --recursive
# ضع APP_ID و APP_HASH في API_KEYS و BuildVars.java
bash telegyou-mod.sh && bash telegyou-ui.sh
# اختيارياً: لتفعيل دعم الإضافات
bash plugins/apply.sh
./gradlew assembleAfatDebug
```

## الاختبارات

```bash
python3 -m unittest discover -s mod/tests -v
python3 -m unittest discover -s plugins/tests -v
```

## الرخصة والإسناد

- **Telegram for Android** / **Telegyou:** [GNU GPL v2.0](LICENSE)
- **Plugins layer:** مستندة إلى نظام إضافات **exteraGram** (`exteraSquad`) المرخص تحت **GPL-3.0-or-later**.
- هذا المشروع غير رسمي وغير تابع لشركة Telegram Messenger Inc.

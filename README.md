# مواقيت الجزائر

## بناء ملف APK عبر GitHub
1. أنشئ مستودعًا جديدًا وارفع إليه محتوى هذا المجلد كاملًا، بما فيه المجلد `.github`.
2. افتح Actions، ثم آخر عملية Build APK.
3. بعد انتهائها نزّل `MawaqitDZ-apk` من قسم Artifacts.

## صوت الأذان
في التطبيق أربعة تسجيلات برخص مفتوحة (انظر `AUDIO_LICENSES.md`)، ويمكن للمستخدم إضافة ملفاته من الإعدادات. لا تضع تسجيلات أخرى في المستودع دون إذن أصحابها.

## نسخة Google Play
أضف في Settings > Secrets and variables > Actions السرّين `KEYSTORE_BASE64` و`RELEASE_PASSWORD`.
بعدها ينتج كل بناء ملف `MawaqitDZ-play-aab` موقّعًا. زد `versionCode` في `app/build.gradle.kts` قبل كل رفع إلى Play.
لا تضع مفتاح النشر في المستودع. سياسة الخصوصية في `docs/privacy.html`.

## قاعدة الحساب
- الفجر 18°، العشاء 17°، العصر بظل المثل، والتقريب إلى الدقيقة الأعلى.
- الإمساك = الفجر - 10 دقائق، المغرب = الغروب + 3 دقائق.
- `OfficialTimesTest` يقارن الإمساك والإفطار بالمواقيت الرسمية ليوم 19 فيفري 2026.

`app/test.keystore` مفتاح تجريبي فقط، ولا يُستعمل للنشر في Google Play.
الخط IBM Plex Sans Arabic برخصة SIL Open Font License 1.1.

<div dir="rtl">

# پوکا آوا (Pokka Ava)

اپلیکیشن اندرویدی **کاملاً آفلاین** تبدیل متن فارسی به گفتار (TTS) مبتنی بر موتور رسمی **[Pokka Mini Q8](https://github.com/bgub/pokka)** (`pokka-mini-1.0-q8`) و کتابخانهٔ بومی Rust (`libpokka_jni.so`)؛ بدون نیاز به اینترنت، بدون دانلود مدل پس از نصب و بدون استفاده از `android.speech.tts.TextToSpeech` یا Ava TTS.

---

## ویژگی‌های کلیدی

- **اجرای ۱۰۰٪ آفلاین روی دستگاه:** وزن‌های مدل، وکودر Vocos Q8، توکنایزر، دیکشنری‌های چندزبانه و ۳۰ صدای داخلی همگی درون یک فایل APK قرار دارند.
- **پخش زنده (استریم) و ذخیرهٔ فایل WAV:** تولید و پخش مستقیم صدا با `AudioTrack` (۲۴ کیلوهرتز، مونو، ۱۶ بیت PCM) به همراه امکان ذخیره و اشتراک‌گذاری فایل WAV.
- **هم‌ترازسازی بلندی صدای چانک‌ها (Gated-RMS Normalization):** نرمال‌ساز دو‌مرحله‌ای انرژی گفتار فعال همراه با محدودکنندهٔ نرم (soft-knee limiter) درون کتابخانهٔ Rust (`native/pokka-android/src/lib.rs`) برای جلوگیری از تغییر ناگهانی بلندی صدا بین جملات و حذف اعوجاج.
- **تنظیمات کامل تولید گفتار:** دسترسی به پارامترهای اصلی مدل (`temp`، `eos_threshold`، `steps_after_eos`، `min_steps_before_eos`، `max_steps`، `chunk_frames`، `seed`) و انتخاب زبان/گوینده.
- **انتخاب پوشهٔ خروجی پیش‌فرض:** پشتیبانی از Storage Access Framework (SAF) در تنظیمات، با بازگشت خودکار به `Music/PokkaAva`.
- **رابط کاربری مدرن Material Design 3:** طراحی راست‌به‌چپ فارسی با فونت‌های محلی `Vazirmatn` و `JetBrains Mono`، چهار پوسته (روشن گرم، تاریک استودیویی، کنتراست بالا، پیروی از سیستم) و چیدمان تطبیقی (`NavigationBar` برای گوشی و `NavigationRail` برای تبلت/تاشو).
- **ابزارهای کاربردی:** تاریخچهٔ تولیدها (Room)، واژه‌نامهٔ تلفظ سفارشی (جایگزینی کلمات پیش از ارسال به موتور)، و پشتیبانی از دریافت متن از طریق منوی اشتراک‌گذاری اندروید (`ACTION_SEND`).
- **حریم خصوصی:** فاقد مجوز اینترنت، فاقد ردیابی یا تحلیل داده، و فاقد مجوزهای گستردهٔ حافظه.

---

## بهینه‌سازی‌های حجم APK

| نسخه | معماری | حجم تقریبی |
|---|---|---|
| `pokka-ava-arm64.apk` | `arm64-v8a` (اغلب گوشی‌های اندروید) | ~۱۴۶ مگابایت |
| `pokka-ava-universal.apk` | `arm64-v8a` + `x86_64` (شبیه‌سازها و کروم‌بوک‌ها) | ~۱۵۱ مگابایت |

بهینه‌سازی‌های اعمال‌شده در این پروژه:
- حفظ حالت فشردهٔ ۶ دیکشنری چندزبانه با پسوند `.gzbin` در `assets/` تا `aapt2` آن‌ها را خودکار باز نکند؛ هنگام استخراج اولیه، نام اصلی `.gz` (مطابق هش‌های `frontend-pin.json`) بازیابی می‌شود (**۲۸.۵ مگابایت صرفه‌جویی**).
- حذف ۴۳ تنسور بدون استفادهٔ Mimi Encoder از `model.safetensors` (**۱۸.۶ مگابایت صرفه‌جویی**) با حفظ دقیق ۴۵۶ تنسور `flow_lm` و `vocos` (`131,976,892` بایت).
- فعال‌سازی R8 (`isMinifyEnabled = true` و `isShrinkResources = true`) و حذف وابستگی‌های بلااستفاده (`classes.dex` حدود ۳.۸ مگابایت).
- بهینه‌سازی تصاویر بنر و آیکون اصلی و سازگاری با صفحات حافظهٔ ۱۶ کیلوبایتی روی `arm64-v8a`.

> **نکته:** به دلیل حذف وزن‌های `mimi` برای کاهش حجم، در این نسخه قابلیت کلون کردن صدا از فایل WAV غیرفعال است (`has_mimi=false`). در صورت نیاز می‌توانید مدل رسمی کامل `pokka-mini-q8` را جایگزین کنید.

---

## ساختار پروژه

```text
├── app/
│   ├── build.gradle.kts              # پیکربندی Gradle، R8 و فیلتر ABI اختیاری (-PpokkaAbi)
│   ├── proguard-rules.pro            # قواعد keep برای JNI و Room
│   └── src/main/
│       ├── assets/pokka-mini-q8/     # مدل Q8، config.json، توکنایزر، دیکشنری‌های .gzbin و ۳۰ صدا
│       ├── jniLibs/                  # کتابخانه‌های از پیش کامپایل‌شدهٔ libpokka_jni.so
│       ├── java/com/example/
│       │   ├── data/                 # مدل‌ها، DataStore، Room و مخزن فایل‌های Pokka
│       │   ├── tts/                  # PokkaNative، استخراج بسته، موتور AudioTrack، WavWriter و SAF
│       │   └── ui/                   # تم M3، کامپوننت‌ها و صفحات استودیو/تاریخچه/واژه‌نامه/تنظیمات
│       └── res/                      # فونت‌های محلی Vazirmatn/JetBrains Mono، آیکون و منابع
├── native/pokka-android/             # کد منبع پل JNI به زبان Rust (شامل نرمال‌ساز Gated-RMS)
├── scripts/strip_mimi.py             # اسکریپت بازتولید حذف تنسورهای Mimi از مدل رسمی
├── .gitattributes                    # تنظیم Git LFS برای فایل‌های *.safetensors
└── .gitignore                        # نادیده گرفتن APK/AAB، کلیدهای امضا و خروجی‌های بیلد
```

---

## راهنمای انتشار و دانلود روی گیتهاب (Git LFS)

- فایل‌های `*.apk`، `*.aab`، `debug.keystore` و `debug.keystore.base64` در `.gitignore` قرار دارند تا فایل‌های حجیم و کلیدهای امضا وارد مخزن نشوند. فایل‌های نصبی نهایی را در بخش **GitHub Releases** منتشر کنید.
- فایل `model.safetensors` (**۱۲۵.۹ مگابایت**) از سقف ۱۰۰ مگابایتی گیتهاب بزرگ‌تر است؛ بنابراین در `.gitattributes` برای **Git LFS** تنظیم شده است:

```bash
git lfs install
git add .
git commit -m "Initial release: Pokka Ava offline Persian TTS"
git push -u origin main
```

اگر نمی‌خواهید مدل را با Git LFS ذخیره کنید، می‌توانید آن را از [مخزن رسمی Hugging Face](https://huggingface.co/bgub/pokka/tree/main/pokka-mini-q8) دریافت کرده و در `app/src/main/assets/pokka-mini-q8/` قرار دهید؛ سپس در صورت تمایل به کاهش حجم (~۱۸.۶ مگابایت) دستور زیر را اجرا کنید:

```bash
python3 scripts/strip_mimi.py app/src/main/assets/pokka-mini-q8/model.safetensors
```

---

## ساخت پروژه (Build)

### پیش‌نیازها
- **Android Studio** یا **JDK 17+** همراه با Android SDK (`compileSdk = 36`, `targetSdk = 36`, `minSdk = 24`)
- کتابخانه‌های `libpokka_jni.so` برای `arm64-v8a` و `x86_64` از پیش در `app/src/main/jniLibs/` قرار دارند و برای بیلد عادی اندروید نیازی به نصب Rust نیست.

### دستورات ساخت
```bash
# ساخت نسخهٔ Universal (arm64-v8a + x86_64)
./gradlew :app:assembleDebug

# ساخت نسخهٔ سبک‌تر فقط برای arm64-v8a
./gradlew :app:assembleDebug -PpokkaAbi=arm64-v8a
```

فایل خروجی در مسیر `app/build/outputs/apk/debug/app-debug.apk` ایجاد می‌شود.

### امضای نسخهٔ Release
برای ساخت Release امضاشده، متغیرهای محیطی `KEYSTORE_PATH`، `STORE_PASSWORD` و `KEY_PASSWORD` را تنظیم کنید (هیچ کلید یا رمز عبوری داخل کد ذخیره نشده است).

اگر keystore ندارید، با JDK یک کلید جدید بسازید و رمزها را در جای امن نگه دارید:
```bash
keytool -genkeypair -v -keystore upload-key.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload
```
این فایل را commit نکنید. برای اولین انتشار می‌توانید از کلید تازه استفاده کنید؛ برای نسخه‌های بعدی باید دقیقاً همان keystore و رمزها را نگه دارید، وگرنه کاربران نمی‌توانند APK جدید را به‌روزرسانی کنند.

### انتشار خودکار در GitHub Releases
فایل `.github/workflows/release.yml` با push کردن هر تگ `v*` دو APK امضاشده (یونیورسال و فقط `arm64-v8a`) و فایل‌های `sourcecode.zip` و `sourcecode.tar.gz` را می‌سازد و در GitHub Release همان تگ قرار می‌دهد. این workflow فایل‌های Git LFS را هم پیش از build دریافت می‌کند. GitHub علاوه بر این، آرشیوهای خودکار Source code را نیز برای تگ منتشرشده نمایش می‌دهد.

در تنظیمات مخزن، این GitHub Actions secrets را اضافه کنید:
- `ANDROID_KEYSTORE_BASE64`: محتوای Base64 فایل keystore؛ در Linux با `base64 -w 0 upload-key.jks` تولید می‌شود.
- `ANDROID_STORE_PASSWORD`: رمز keystore.
- `ANDROID_KEY_PASSWORD`: رمز کلید با alias `upload`.

از همان keystore نسخه‌های قبلی استفاده کنید تا نصب به‌روزرسانی‌ها ممکن بماند. سپس برای انتشار نسخهٔ `v1.0.0`:
```bash
git tag v1.0.0
git push origin v1.0.0
```

### بازسازی کتابخانهٔ بومی Rust (اختیاری)
در صورت تغییر `native/pokka-android/src/lib.rs`، پوشهٔ `pokka-android` را درون workspace مخزن [bgub/pokka](https://github.com/bgub/pokka) (`rust/`) قرار دهید و با Android NDK برای هدف‌های `aarch64-linux-android` و `x86_64-linux-android` (با فلگ `-C link-arg=-Wl,-z,max-page-size=16384`) کامپایل و در `app/src/main/jniLibs/` جایگزین کنید.

---

## منابع و مجوزها

- **موتور TTS:** [bgub/pokka](https://github.com/bgub/pokka) (`pokka-core` v1.0.5) و مدل [pokka-mini-q8](https://huggingface.co/bgub/pokka/tree/main/pokka-mini-q8)
- **الهام رابط کاربری:** [mallahyari/tiny-ava](https://github.com/mallahyari/tiny-ava)
- **صدای فارسی (`fa`):** برگرفته از `MahtaFetrat/Mana-TTS` تحت مجوز **CC0-1.0**
- **فهرست کامل مجوز صداها:** `app/src/main/assets/pokka-mini-q8/voices/ATTRIBUTION.md`
- **مجوز دیکشنری‌های چندزبانه:** `app/src/main/assets/pokka-mini-q8/assets/LICENSES.md`

</div>

# ULTRON — পরবর্তী কাজের প্যাকেজ

## এই প্যাকেজে যা করা হয়েছে
- Java ও Kotlin compilation target Java 17 করা হয়েছে।
- GitHub Actions workflow-তে সঠিক `:app:assembleDebug` task দেওয়া হয়েছে।
- Android SDK setup-এ obsolete `tools` package বাদ দেওয়া হয়েছে।
- `backend/server.py`-এ server-side AI backend-এর নমুনা যোগ করা হয়েছে। API key APK-তে রাখা যাবে না।

## AI backend চালুর জন্য
1. `backend/server.py` HTTPS reverse proxy-সহ একটি server-এ deploy করতে হবে।
2. Server environment-এ `OPENAI_API_KEY` দিতে হবে।
3. Android app-এর backend URL `MainActivity.kt`-এ থাকা placeholder-এর বদলে HTTPS URL করতে হবে।
4. Production-এর আগে authentication, rate limit ও abuse protection যোগ করতে হবে।

## এখনো অসম্পূর্ণ
- Offline “Hey ULTRON” শনাক্তকারী engine/model এই ZIP-এ নেই।
- Screen-off wake-word listening/foreground microphone service এখনো নেই।
- ফোন কল/SMS voice action এখনো নেই।
- এই project এখানে Android SDK দিয়ে compile বা ফোনে পরীক্ষা করা হয়নি।

Sherpa-onnx wake-word চালাতে Android runtime, উপযুক্ত keyword spotting model, tokens/config এবং audio capture pipeline একসঙ্গে দরকার। শুধু demo APK install করলে এই অ্যাপে wake-word যোগ হয় না।

## পুরুষ ও নারী কণ্ঠ
অ্যাপে নারী কণ্ঠ ও পুরুষ কণ্ঠ বেছে নেওয়ার বাটন যোগ করা হয়েছে। Android Text-to-Speech API-তে কণ্ঠের লিঙ্গের জন্য নির্ভরযোগ্য standard field নেই; তাই ইনস্টল করা voice-এর নামের মধ্যে male/female ইঙ্গিত থাকলে সেটি বেছে নেওয়ার চেষ্টা করে। না পেলে ফোনের default voice-এ ফিরে যায়। বাংলা ভাষায় দুই ধরনের কণ্ঠ সব ফোনে পাওয়া যায় না। Google Speech Services / ফোনের Text-to-Speech settings থেকে Bengali voice data ইনস্টল বা আপডেট করতে হবে। এই দুই কণ্ঠ বাস্তব ডিভাইসে এখনো পরীক্ষা করা হয়নি।


## Voice selector visibility fix
নারী/পুরুষ কণ্ঠ বাছাইয়ের বাটন এখন ULTRON শিরোনামের ঠিক নিচে রাখা হয়েছে, যাতে প্রথম স্ক্রিনেই দেখা যায়। বাটনে চাপলে একটি ছোট বাংলা test phrase শোনাবে। Android TTS ইঞ্জিনে gender-labelled voice না থাকলে ডিফল্ট কণ্ঠই শোনা যেতে পারে।

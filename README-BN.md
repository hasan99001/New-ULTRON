# ULTRON — সংশোধিত Android Build প্যাকেজ

## এই ZIP-এ কী আছে
- সঠিক Android project folder structure (`app/` module)
- Java/Kotlin target 17
- Android Gradle Plugin ও Kotlin plugin version নির্দিষ্ট করা
- `:app:assembleDebug` দিয়ে APK build করার GitHub Actions workflow
- বাংলা SpeechRecognizer ও Text-to-Speech-সহ প্রাথমিক Compose UI

## GitHub-এ বসানোর নিয়ম
1. আপনার `New-ULTRON` repository খুলুন।
2. পুরোনো ফাইলগুলোর backup রাখুন।
3. এই ZIP extract করে ভেতরের ফাইলগুলো repository-র মূল ফোল্ডারে upload করুন; একই নামের ফাইল replace করুন।
4. GitHub Actions ট্যাবে গিয়ে `Build ULTRON Android APK` workflow চালু করুন।
5. Build সফল হলে Actions run-এর Artifacts থেকে `ULTRON-debug-APK` নামের ফাইল নামান।

## গুরুত্বপূর্ণ সীমাবদ্ধতা
এটি একটি build-ready প্রাথমিক সংস্করণ, সম্পূর্ণ ULTRON নয়।
- AI server/API এখনো সংযুক্ত নয়; chat-এ স্থানীয় acknowledgement দেখায়।
- Offline “Hey ULTRON” wake-word model এই প্যাকেজে নেই।
- ফোন কল/SMS-এর মতো phone actions নেই।
- Bengali speech recognition ফোনের Speech Services এবং ইন্টারনেট/ডিভাইসের ভাষা-সাপোর্টের ওপর নির্ভর করতে পারে।
- বাস্তব Android ফোনে পরীক্ষা করা হয়নি।

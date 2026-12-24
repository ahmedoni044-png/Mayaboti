# আমার টুইন — Multi-User Android APK গাইড

এই প্রজেক্টটিতে **একাধিক ব্যবহারকারীর Gmail / Google লগইন (Firebase Auth)** এবং **কথা বললেই নিজে নিজে মোবাইল অ্যাপ ওপেন** করার পূর্ণ সুবিধা যুক্ত করা আছে।

## গুরুত্বপূর্ণ নিরাপত্তা নোট
এই APK-এর ভেতরে কোনো Gemini API Key রাখা হয়নি। অ্যাপটি আপনার নিচের সার্ভারে নিরাপদে যুক্ত হয়ে উত্তর আনে:
`https://ais-dev-y7xm42gjhes7d4dugtmcab-171776726991.asia-northeast1.run.app`

## কীভাবে যেকোনো Gmail দিয়ে রেজিস্ট্রেশন ও লগইন চালু করবেন (Multi-User Firebase Setup)
1. **Firebase Console** (console.firebase.google.com)-এ গিয়ে আপনার প্রজেক্টটি খুলুন।
2. **Authentication → Sign-in method** থেকে **Email/Password** এবং **Google**—দুটোই চালু করুন।
3. **Project Settings → Add app → Android** বেছে নিয়ে নিচের তথ্য দিন:
   - Package name: `com.amartwin.assistant`
   - SHA-1 fingerprint: Android Studio বা GitHub Actions লগের `Print Debug SHA-1` ধাপ থেকে কপি করুন।
4. ডাউনলোড করা `google-services.json` ফাইলটি এই প্রজেক্টের `app/google-services.json` জায়গায় রাখুন (অথবা ওয়েব অ্যাপে ZIP ডাউনলোডের আগেই আপলোড করে দিন)।
5. এখন আবার GitHub Actions বা Android Studio দিয়ে বিল্ড করলেই যেকোনো ইউজার রেজিস্ট্রেশন ফর্ম (নাম, জিমেইল, ফোন, ভিলেজ, পোস্ট, পোস্ট কোড, থানা, জেলা, পাসওয়ার্ড) পূরণ করে লগইন করতে পারবে—এবং প্রতিটি ইউজারের আলাপ ও তথ্য আলাদা থাকবে!

## উপায় ১: GitHub থেকে (Android Studio বা ভারী কম্পিউটার ছাড়াই!)
1. ডাউনলোড করা ZIP ফাইলটি **Unzip** করুন।
2. GitHub-এ একটি নতুন Repository তৈরি করে `AmarTwinAndroid` ফোল্ডারের ভেতরের সব ফাইল (**.github** সহ) আপলোড করুন।
3. **Actions** ট্যাবে গিয়ে `Build Android APK` শেষ হলে **Artifacts → AmarTwin-APK** ডাউনলোড করুন।
4. `app-debug.apk` ফাইলটি যেকোনো Android ফোনে ইনস্টল করুন!

## উপায় ২: কম্পিউটারে Android Studio দিয়ে
1. আনজিপ করা ফোল্ডারটি **Android Studio**-তে **Open** করুন।
2. **Build → Build Bundle(s) / APK(s) → Build APK(s)** ক্লিক করুন।
3. তৈরি হওয়া `app-debug.apk` ফোনে ইনস্টল করুন।

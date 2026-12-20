# AHAD AI

বাংলা টেক্সট AI সহকারী (Android). Android 8.0+; Android SDK 35; Java 17; Gradle 8.9.

## গোপনীয়তা
Manifest-এ শুধু INTERNET permission আছে। ছবি, ভিডিও, অডিও, গ্যালারি, ক্যামেরা, মাইক্রোফোন, কন্টাক্ট, SMS, ফোন, লোকেশন বা Accessibility permission নেই। অ্যাপের মধ্যে কোনো মিডিয়া ফাইল ব্রাউজার নেই।

## অনলাইন AI
Settings-এ নিজের provider-এর সম্পূর্ণ chat-completions endpoint, model এবং API key দিন। API key ডিভাইসের app-private preferences-এ থাকে; source code বা repository-তে রাখা হয়নি।

## Build
GitHub Actions-এ Actions tab থেকে Build AHAD AI APK workflow চালান। সফল হলে Actions run-এর Artifacts থেকে AHAD-AI-debug-apk ZIP ডাউনলোড করুন, ZIP extract করে app-debug.apk ইনস্টল করুন।

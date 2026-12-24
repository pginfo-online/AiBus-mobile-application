1 . Update app/build.gradle.kts:


buildConfigField("String", "API", "\"https://api.aibus.store/api/v1/\"")


https://api.aibus.store/api/v1



## 2

cd /Users/worknai/Documents/2030/jan/AiBusNew/mobile

adb -s 24c3c4f4 reverse tcp:3009 tcp:3009


## 3


./gradlew assembleDebug

adb -s 24c3c4f4 install -r app/build/outputs/apk/debug/app-debug.apk


## 4 


adb -s 24c3c4f4 shell am start \
  -n com.worknai.aibus.debug/com.worknai.aibus.MainActivity








/////////////////


with the live url : https://api.aibus.store

cd /Users/worknai/Documents/2030/jan/AiBusNew/mobile

export PATH="$PATH:/Users/worknai/Library/Android/sdk/platform-tools"

adb devices
./gradlew :app:assembleDebug
adb -s 24c3c4f4 install -r app/build/outputs/apk/debug/app-debug.apk
adb -s 24c3c4f4 shell am start \
  -n com.worknai.aibus.debug/com.worknai.aibus.MainActivity
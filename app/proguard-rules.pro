-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*,Exceptions,MethodParameters,SourceFile,LineNumberTable
-keepparameternames

# Cashfree Payment Gateway SDK (core, ui, network, base, analytics, image-caching)
-keep class com.cashfree.pg.** { *; }
-keep interface com.cashfree.pg.** { *; }
-keeppackagenames com.cashfree.pg.**
-dontwarn com.cashfree.pg.**

# Preserve WebView JS bridges used inside Cashfree checkout (UPI intent, OTP, passkeys, NFC)
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Preserve checkout response callbacks invoked on MainActivity
-keepclassmembers class * implements com.cashfree.pg.core.api.callback.CFCheckoutResponseCallback {
    public void onPaymentVerify(...);
    public void onPaymentFailure(...);
}

# Google Play Integrity used by Cashfree SDK
-keep class com.google.android.play.core.integrity.** { *; }
-dontwarn com.google.android.play.core.integrity.**

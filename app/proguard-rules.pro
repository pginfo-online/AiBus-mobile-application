# Preserve callbacks reached from the hosted checkout.
-keepclassmembers class * implements com.razorpay.PaymentResultWithDataListener {
    public void onPaymentSuccess(...);
    public void onPaymentError(...);
}
-keepclassmembers class * implements com.razorpay.ExternalWalletListener {
    public void onExternalWalletSelected(...);
}
-keep class com.razorpay.** { *; }
-dontwarn com.razorpay.**
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

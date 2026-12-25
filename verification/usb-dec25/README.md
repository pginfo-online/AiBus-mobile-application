# Android and backend verification, 25 December 2026

## Payment investigation

The local backend configuration selected the live Cashfree API. The previous debug build accepted either environment by default. The original APK was absent from the attached phone, with no matching crash trace or exit history. The unmodified USB build opened sandbox checkout on the OnePlus NE2211 running Android 16. The installation channel and production configuration remain possible causes of the reported dismissal. No observed stack trace establishes a production cause.

The Android build now pins debug to sandbox and release to production. The checkout request declares the expected environment. The updated backend rejects a mismatch before creating a checkout session, and the client validates the returned session again before invoking the SDK. A prior seat hold can still exist. Older servers ignore the new header, so deploy the backend first. An ordinary debug build still targets the configured remote API. Use the USB flavor for local sandbox testing.

The adapter creates orders with at least 16 minutes of validity, while the payment service formerly retired pending rows after 14 minutes. That left a period in which a second payable order could be issued. The service now blocks replacement until reconciliation. The original order is reusable during the resume window if the stored amount, identity and remaining hold permit. Retrying an ambiguous gateway call derives the same merchant ID from the same booking version. Server verification checks gateway order ID, booking binding, currency, capture and amount. App callbacks only prompt verification.

## Reproduction

Use a dedicated local PostgreSQL database named aibus_uat_* and Redis. Set AIBUS_LOCAL_DB and supply sandbox CASHFREE_URL, CASHFREE_CLIENT_ID, CASHFREE_CLIENT_SECRET and test callback URLs through the process environment. Keep live credentials and production endpoints out of the test process. In baceknd run `bash scripts/local-mobile-uat.sh` with IAMGDS demo account 50. The test run used the same isolation checks with the TypeScript entry point to avoid changing tracked build output.

From mobile, run the following with the phone attached.

```sh
adb reverse tcp:4187 tcp:4187
./gradlew -PAIBUS_USB_UAT=true :app:installDebug :app:installDebugAndroidTest
adb shell am start -n com.worknai.aibus.uat/com.worknai.aibus.MainActivity
```

Use the simulated OTP in the local test UI. Search Madras to Bangalore on an available future date and choose the ₹210 demo service. Select Vellore and Anand Rao Circle. Use Cashfree Test Wallet and its displayed simulator challenge. Never submit a real payment during this exercise.

## Observed results

| Check | Outcome |
| --- | --- |
| Backend | TypeScript compilation and 96 tests in 18 suites passed. Tests cover wrong environment, stale order replacement, timeout retries, booking binding, chart query validation and overlapping single-bus searches. |
| Local HTTP smoke | 193 routes exercised. Responses included 55 HTTP 200, 2 redirects, 22 HTTP 400, 84 HTTP 401, 5 HTTP 403 and 25 HTTP 404. No 5xx. This checks routing, access and error handling. It does not cover every successful business operation. |
| Mobile and ticket contracts | Simulated OTP, refresh, profile, passenger changes, bookings and logout passed. Ticket lookup by booking, PNR and ticket number, PDF signature, no-store response and cross-account rejection passed. |
| Android | 16 JVM tests passed. USB debug and minified unsigned release APKs built. Lint reported one existing UseKtx advisory. The storage code needs the Boolean result of commit for critical writes. |
| Device interactions | Home, help, tab navigation, passenger CRUD, city and bus search, filtering, fare sheet, boarding and dropping, seat selection, journey sheet swipe up, swipe down and close, empty and populated booking refresh passed. The demo inventory exposed single decks. |
| Contact reuse | Opt-in saved a phone and email using the existing Android Keystore vault. A new app process reopened passenger entry and the fields matched. Unchecking removed the encrypted entry. Guest and signed-in vault keys are separate. Account contact data is removed on logout. |
| Signed-in payment | Closed Cashfree from the wallet screen and resumed the original order. Test Wallet paid ₹210. The app confirmed the ticket, cancelled it, and showed the completed refund. The automated journey took 233.884 seconds including simulator input and settlement. |
| Guest recovery | Force-stopped the UAT app during checkout, intentionally terminating instrumentation. Cold launch recovered the pending booking. A simulated bank decline displayed an error and allowed resuming. A successful retry issued a ticket on the same order. Cancellation returned a ₹210 refund request. This recovery was checked manually on the device. |
| Local performance | With raised local limits, 400 warm requests per endpoint at concurrency 20 produced city p50/p95/p99 of 13/22/28 ms and bus search 4/12/20 ms. One of five concurrent attempts to consume the same OTP succeeded. |

## Remaining release checks

The six supplied reference images guided the layout. The app displays an operator score only when a valid five-point rating is supplied. The demo response contained none. The route lists the supplied pickup and drop locations. These do not establish the full list of intermediate towns or on-time performance.

The rollout still needs a store-distributed release test with the configured production merchant, physical UPI app switching and provider-delivered webhook evidence. No production money, SMS or email was used. The local run used verification polling and the recovery scanner. Exercise split-wallet checkout, dual decks, larger fonts, low-memory devices, multiple API replicas and provider timeouts before general release. Measure cold-cache latency, database lock waits, gateway throttling, queue age and reconciliation backlog under sustained mixed traffic. In-process search coalescing and real-time notifications do not coordinate across replicas.

Do not publish the pre-existing signed bundles as this build. Backend source must be rebuilt for deployment. The test build compiled into a separate output directory.

## Final settlement and device captures

Four sandbox orders of ₹210 each reached REFUNDED. Four refunds totaling ₹840 reached COMPLETED. The baseline run and the revised signed-in and guest runs issued three demo tickets, all subsequently cancelled. The fourth test deliberately expired the hold before capture and issued no ticket. The first runner was interrupted by APK replacement during refund polling. Database verification confirmed settlement, and the replacement run completed its full on-device assertion. The final UI-only changes were followed by another successful device search, filter and seat test.

[City search](city.png) · [Results](results.png) · [Selected seat](seats.png) · [Cancellation policy](policy.png) · [Journey stops](stops.png)

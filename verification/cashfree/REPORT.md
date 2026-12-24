# AiBus Android and B2C verification • 23 December 2026

## Test environment

A disposable local PostgreSQL schema, local Redis, simulated SMS, disabled outbound email, GDS demo inventory and Cashfree sandbox were used. The local authentication limit was raised to 100 after the default limit returned 429 during repeated test sign-ins. Production settings were unchanged. No real funds were charged.

## Results

| Check | Observed result |
| --- | --- |
| Backend build and Vitest | Build succeeded after adding explicit rate limiter types. 80 tests passed across 15 files. |
| [HTTP route smoke test](route-smoke.tsv) | All 181 registered method and path combinations exercised. 52 returned 200, 2 returned 302, 21 returned 400, 81 returned 401, 1 returned 403 and 24 returned 404. No 5xx responses. |
| Protected route checks | 124 requests without credentials returned 401. |
| [Mobile API contracts](mobile-contract.txt) | OTP, token rotation, profile, wallet, passenger changes, history, logout and error responses exercised. |
| [Email authentication](email-auth.txt) | Registration, login, refresh and logout succeeded. Refresh after logout returned 401. |
| [Ticket contracts](ticket-contract.txt) | Ticket lookup by booking, PNR and ticket identifiers, PDF response and cache policy, cross-account denial, profile edits and passenger CRUD passed. |
| Offers | Valid codes applied. Unknown, expired and ineligible codes returned errors. |
| [Cashfree lifecycle](lifecycle.txt) | Two distinct ₹210 payments settled and were fully refunded. Both bookings ended CANCELLED, both payments REFUNDED and both refunds COMPLETED with gateway refund IDs. |
| Android | 13 JVM tests passed. Debug UAT APK and minified unsigned release APK built successfully. |

The backend lifecycle used the sandbox UPI simulator and checked payment resume, hosted checkout, verification, ticket issuance, cancellation and settlement. A separate wallet test verified that concurrent payment verification and webhook replay credited the wallet once.

The Pixel 9 emulator used the Android Cashfree SDK with the sandbox Test Wallet. BookingJourneyTest.walletCycle ran in cashfree mode. It exercised OTP sign-in, Madras to Bangalore search, seat selection, boarding and drop-off, passenger entry, review, checkout, confirmation, cancellation and automatic refund updates. The sandbox simulator was completed manually. The test passed in 216.788 seconds.

## Android implementation

The Android app uses com.cashfree.pg:api:2.8.1. Checkout and resume require matching merchant, gateway and SDK order IDs, a payment session and the expected gateway environment. Debug builds require sandbox and release builds require production. Use the AIBUS_USB_UAT Gradle property with adb reverse tcp:4187 tcp:4187 for local testing. A debug build pointed at an API returning production sessions will refuse to open checkout.

The SDK callback triggers server verification. It does not grant ticket status. The app keeps the pending order identifiers in encrypted storage, checks booking state after interruptions and can resume the original order. Account refresh uses a separate dispatcher and a session generation to prevent a failed request from being replayed under another signed-in user.

## Release limits

Route smoke tests include missing identifiers and validation failures. They do not demonstrate successful business outcomes for every endpoint. The emulator payment test preceded the final home layout, compact deck selector, guest history batching, keyboard handling and callback refinements. A fresh emulator launch was blocked by host disk capacity. Rerun the device suite on the final build, including guest and split payments, interrupted checkout, process recreation, large fonts, tablets, dark mode and real-device UPI app switching. Verify production gateway configuration and webhook delivery before rollout.

The signed artifacts already in the workspace predate this migration. Do not publish them as this build. Historical verification files outside this directory describe older builds.

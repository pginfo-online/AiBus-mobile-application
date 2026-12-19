# AiBus Android redesign and booking verification

Tested on 19 December 2026 with the Pixel 9 Android 16 emulator, local Express server, disposable PostgreSQL database, Redis, simulated OTPs, GDS demo inventory and Razorpay test mode. No production deployment or live payments.

## What changed

The 17 images in mobile/ui informed the bus flow. See the emulator captures for [home](home.png), [results](results.png), [seats](seats.png), [price breakdown](fare.png), [confirmation](confirmation.png), [bookings](bookings.png), [ticket](ticket.png) and [failed payment](failed.png). These use synthetic customer details.

The supplied AiBus logo appears in the launcher, home, ticket and Razorpay checkout. The top shortcuts stay within available bus services. Booking for women preselects Female for unrestricted seats and allows edits. The supplier still controls gender restrictions. The calendar uses the Indian travel date. Account access is in the home header. The new history illustration is drawn locally in Compose. Upcoming cards precede history filters. PDF sharing opens the Android chooser with a temporary read grant.

The mobile checkout stores the original identifiers in encrypted storage. Server events prompt an authorized booking read, and the visible ticket retries with jitter and increasing delays up to 30 seconds. Checks resume on foreground or reconnection. Only a server-confirmed booking can display confirmation. The service now reads the updated booking after creating the payment intent, checks the order identity and guards failure transitions against concurrent capture. A pending refund keeps its gateway identifier for subsequent reconciliation.

## Test results

* The Android debug build, 11 JVM tests and lint passed. Lint reported 29 warnings concerning dependencies, resources, API compatibility and Kotlin style. The backend compiled and 67 Vitest tests passed.
* Search used Madras to Bangalore on 23 December. The provider also uses Chennai as an alias. The ₹210 service included ₹200 base fare and ₹10 taxes and fees. The TEST25 coupon brought the payable fare to ₹185.
* [Database reconciliation](reconciliation.txt) shows three wallet purchases and one Razorpay purchase with tickets. All four were cancelled and the refunds totalled ₹790. The test wallet returned to ₹1,000. The hosted demo bank required a manual success selection. The app detected confirmation and the eventual refund without a manual refresh.
* A separate checkout was deliberately force-stopped while the gateway was open. Restart showed the original order. After resuming, selecting demo bank failure and leaving checkout, the ticket screen automatically reported failure. There was only one payment record for that booking, with no ticket. The forced stop ended its instrumentation process. The restart and failure checks used the emulator directly.
* A test caught a Home navigation loop from Account and an unreliable wallet toggle. Both were fixed. The repeat discounted wallet journey opened the fare sheet, selected stops and a passenger, verified the discount, paid, opened the confirmed trip through My bookings, checked the PNR and cancelled. Earlier unfinished test holds were left to expire under the existing supplier policy.
* API checks covered OTP, session refresh, unsigned webhook rejection, validation, offers, saved passengers, ticket number and PNR lookup, PDF headers, and denial of another account’s ticket and PDF. PDF preview and availability of download and sharing controls were checked. No external sharing was performed.

## Release checks still open

The references include hotels, trains, metro, ratings, tracking, WhatsApp updates, rewards and other capabilities beyond the tested bus contracts. The app does not fabricate those services or claims. The demo service was single-deck. Exact visual parity, multi-deck and restricted inventory on physical devices, guest and split payments end to end, actual notification delivery, accessibility with screen readers, release signing and live payment settlement remain unverified.

Server events are process-local. A status change on a different worker can take until the next timed read. Validate multi-instance delivery and capacity under load, including reconnect storms, queue backlog, gateway limits and database connection limits. Test failover and restore, review auth and guest access, rotate any exposed signing credentials, and complete a security review before launch. A debug build and functional tests do not establish capacity for millions of users.

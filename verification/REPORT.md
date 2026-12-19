# AiBus verification · 15 December 2026

**Release decision — UAT only.** The checked-out backend is Express, TypeScript and Prisma. The development build connects to a loopback server through USB reverse forwarding. Tests used an isolated PostgreSQL database, a separate Redis namespace, simulated OTP delivery, GDS test inventory, wallet test credit and Razorpay test mode. No production service was deployed.

## Research and scope

The signed-in [redBus account](https://www.redbus.in/myaccount#MyTrips) separates upcoming and past trips, links to refund detail and provides a booking action on empty screens. The [offer catalogue](https://www.redbus.in/offers) uses offer categories, expiry, code copy and terms sheets. AiBus uses the available bus inventory and backend discount types. It keeps cancelled bookings separately searchable. Rebooking fills the two city IDs and resets the date to today, requiring fresh inventory and an explicit purchase.

The [redBus home page](https://www.redbus.in/), Pune to Latur results, seat selection and the 12 images under ui informed the mobile layout. Public booking paths on [AbhiBus](https://www.abhibus.com/), [ixigo](https://www.ixigo.com/buses) and [MakeMyTrip](https://www.makemytrip.com/bus-tickets/) were secondary references for route entry, search and promotions. This was a review of observable flows. Competitor internals and their complete native screens were unavailable. No competitor purchase was made.

## Service and device evidence

* [Route inventory](routes.txt) covers 176 routes. [Access checks](access.txt) verified 124 protected routes returned 401 without credentials. [Mobile checks](mobile-contract.txt) include OTP, refresh, wallet, saved passengers, history, invalid dates and unsigned webhook rejection. The [backend suite](backend-tests.txt) includes ownership and payment resume tests.
* Partner and Transaction documentation were exercised together via scripts/uat-cycle.cjs. The supplier run listed 29,412 cities, searched Madras to Bangalore for 18 December, retrieved service 543 and layout, held a seat with passenger details, booked, checked status 1 and PNR details, quoted and cancelled, and verified ₹210 returned and supplier balance restored.
* [First five AiBus cycles](reconciliation.txt) include an API wallet run, two USB wallet runs and two operator-assisted Razorpay test runs. All five were cancelled. Gateway refunds took roughly 126 and 146 seconds. A restarted payment reused its original order. An incorrect order was rejected. The gateway activity interrupted automated UI control, so operator-assisted results are separate from fully automated coverage.
* [Offer checks](offers.txt) use local database fixtures. They verify pagination, type, expiry, detail terms, flat and percentage discounts, invalid code and minimum fare. [Discounted USB run](discount-wallet.txt) exercised search through refund. ₹210 less ₹25 produced a ₹185 debit and refund. [Final balances](final-balances.txt) show ₹1,000 wallet refunds, ₹609 gateway refunds and ₹500 restored wallet credit. A separate confirmed 17 December booking found in the database was left untouched. The seven AiBus test purchases for 18 December were all cancelled. The database also contains a separate cancelled ₹189 booking for 17 December. Both 17 December records were left unchanged.
* The Android tests ran on a USB OnePlus NE2211, Android 16. Test methods are argument-gated. The instrumentation runner includes skipped methods in its summary. The debug build is for local testing. Release compilation uses an invalid placeholder HTTPS host for R8 verification only.

## Remaining release work

Provision a real HTTPS environment and release signing. Rotate shared supplier and documentation credentials. Validate live SMS, mail, signed webhooks, reconciliation alerts and settlement in the intended environment. Exercise authorized admin and agent flows, guest recovery across reinstalls where supported, multi-seat partial cancellations and support escalation. Test Pixel 9 and 10, larger fonts, TalkBack, process death and network transitions. Resolve lint warnings and complete performance, accessibility, security and load gates before publishing. There is no measured capacity claim. This implementation uses package boundaries in one Gradle module, explicit cursor loading, and server-owned financial reconciliation.

## Final regression checks

The [populated history run](history.txt) used a temporary historical expired hold and verified that rebooking restored the route. It also checked live cancelled history, refund detail, offer filtering, copying and preselection. The fixture was removed, and the [empty history run](empty-history.txt) verified the search action. Removing only the USB forward initially left a pooled connection alive. A cold launch without forwarding verified the [saved and offline states](offline.txt). The USB forward was restored. See the [offer screen on device](offers.png).

Nine Android JVM tests passed. Debug lint found 0 errors and 21 warnings covering dependency versions, unused resources and one KTX suggestion. Both debug and unsigned minified release builds compiled. The availability of a test build does not imply release approval.


## Ticket, personal information and passenger follow-up

The [signed-in account](https://www.redbus.in/myaccount#MyTrips) and the provided images informed the four bottom destinations, account menu, trip groups and ticket layout. Offers is now under More in Account and remains available from Home and checkout. Personal information separates the login identity from editable contact fields. Passenger records support age or date of birth and an optional mobile number. The supplier hold contract accepts M and F only. Other saved gender values cannot be applied automatically.

[Ticket and profile API tests](ticket-contract.txt) exercised the owner PDF, cache headers, denied guest and different-account access to an account ticket, number/PNR/booking reference searches, profile update and restoration and passenger create, edit, delete and list. The app uses the original server PDF. On the USB device the test opened a cancelled ticket, checked PNR actions, rendered a PDF, opened and dismissed the Android share sheet without sending, saved AiBus-ticket.pdf through the system picker and verified the PDF signature in Downloads.

The [USB module run](modules.txt) exercises the personal information form, new test passenger lifecycle, ticket preview, help, real city search, date selection, filters, seat legend and selection. It does not execute all argument-gated methods. A [separate wallet test](ticket-wallet.txt) completed a new discounted purchase and full refund after the screen changes. The 18 December service tested here had a single lower deck. Two-deck layout and gender restrictions still need representative supplier inventory on real devices.

AiBus does not expose live GPS coordinates, operator ratings, an incentive or scratch-card system, travel distance or carbon metrics, referral claims, travel insurance, schedule changes, or live customer chat through the reviewed retail contracts. The UI omits unsupported controls and values. A GPS availability filter uses the supplier flag only. Visual parity across every device has not been established.

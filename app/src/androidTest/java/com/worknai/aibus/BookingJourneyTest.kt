package com.worknai.aibus

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.*

class BookingJourneyTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun find(m: SemanticsMatcher): SemanticsNodeInteraction {
        ui.waitUntil(45000) { ui.onAllNodes(m).fetchSemanticsNodes().isNotEmpty() }
        return ui.onAllNodes(m)[0]
    }

    private fun capture(name: String) {
        if (
            !BuildConfig.DEBUG ||
                InstrumentationRegistry.getArguments().getString("screens") != "yes"
        )
            return
        ui.waitForIdle()
        android.os.SystemClock.sleep(450)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
        java.io.File(instrumentation.targetContext.cacheDir, "uat-$name.png").outputStream().use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        bitmap.recycle()
    }

    private fun tap(t: String) = find(hasText(t)).performClick()

    private fun fill(label: String, value: String) =
        find(hasSetTextAction() and hasText(label)).performTextInput(value)

    private fun city(label: String, name: String) {
        tap(label)
        find(hasSetTextAction())
        if (label == "From") capture("city")
        find(hasSetTextAction()).performTextInput(name)
        find(hasText(name) and !hasSetTextAction()).performClick()
    }

    private fun pickCalendarDay(dayArg: String) {
        find(hasContentDescription("Choose date")).performClick()
        find(hasText("Select Date"))
        capture("date")
        val dayNum = dayArg.filter(Char::isDigit).ifEmpty { dayArg }
        find(hasText(dayNum) and hasClickAction()).performClick()
    }

    @Test
    fun homeAndHelp() {
        find(hasText("Search buses")).assertIsNotEnabled()
        tap("Help")
        find(hasText("View bookings")).performScrollTo().performClick()
        find(hasText("My bookings")).assertExists()
    }

    @Test
    fun tabHeaders() {
        listOf("Bookings" to "My bookings", "Help" to "Help", "Offers" to "Offers").forEach {
            (tab, title) ->
            tap(tab)
            find(
                hasText(title) and
                    SemanticsMatcher.keyIsDefined(
                        androidx.compose.ui.semantics.SemanticsProperties.Heading
                    )
            )
            ui.waitForIdle()
            ui.onNodeWithContentDescription("Back").assertDoesNotExist()
        }
    }

    private fun signIn(phone: String = "9999999101") {
        tap("My Account")
        find(hasText("Sign out") or hasText("Get OTP"))
        if (ui.onAllNodesWithText("Sign out").fetchSemanticsNodes().isEmpty()) {
            fill("+91   Mobile number", phone)
            tap("Get OTP")
            val hint =
                find(hasText("Local test mode", substring = true))
                    .fetchSemanticsNode()
                    .config[androidx.compose.ui.semantics.SemanticsProperties.Text]
                    .first()
                    .text
            fill("One-time password", hint.substringAfterLast(" "))
            if (hint.substringAfterLast(" ").length != 6) tap("Verify OTP")
        }
        find(hasText("Wallet balance", substring = true))
    }

    @Test
    fun savedRefunds() {
        Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("uat") == "history")
        signIn()
        tap("Bookings")
        tap("Past")
        find(hasText("Past bookings"))
        tap("Cancelled")
        find(hasTestTag("live-booking"))
        find(hasTestTag("trip-list")).performTouchInput { swipeDown() }
        ui.waitForIdle()
        find(hasTestTag("live-booking") and hasText("Cancelled")).performClick()
        find(hasText("Booking cancelled"))
        find(hasText("COMPLETED", substring = true))
        find(hasText("Check latest status")).performClick()
        find(hasText("COMPLETED", substring = true))
    }

    @Test
    fun emptyPast() {
        Assume.assumeTrue(
            InstrumentationRegistry.getArguments().getString("fixture") == "empty" &&
                BuildConfig.DEBUG
        )
        signIn()
        tap("Bookings")
        tap("Past")
        find(hasText("No past bookings"))
        find(hasTestTag("trip-list")).performTouchInput { swipeDown() }
        ui.waitForIdle()
        find(hasText("No past bookings"))
        tap("Find a bus")
        find(hasText("Search buses"))
    }

    @Test
    fun pastRoute() {
        Assume.assumeTrue(
            InstrumentationRegistry.getArguments().getString("fixture") == "past" &&
                BuildConfig.DEBUG
        )
        signIn()
        tap("Bookings")
        tap("Past")
        find(hasText("Past bookings"))
        find(hasTestTag("live-booking"))
        find(hasText("UAT-PAST-ONLY", substring = true)).performClick()
        find(hasText("HOLD EXPIRED"))
        find(hasText("Book this route again") and isEnabled()).performScrollTo().performClick()
        find(hasText("Madras"))
        find(hasText("Bangalore"))
        find(hasText("Search buses")).assertIsEnabled()
    }

    @Test
    fun offers() {
        Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("uat") == "history")
        find(hasText("View all offers")).performScrollTo().performClick()
        ui.onAllNodesWithText("Percentage").onLast().performClick()
        tap("RIDE10")
        tap("Copy code RIDE10")
        find(hasText("Copied RIDE10"))
        tap("Use on my next trip")
        find(hasText("RIDE10 selected for checkout"))
        find(hasText("Remove")).assertExists()
    }

    @Test
    fun walletCycle() {
        val args = InstrumentationRegistry.getArguments()
        val mode = args.getString("uat")
        val gateway = mode in listOf("cashfree", "guest", "split", "contactOnly")
        Assume.assumeTrue((gateway || mode == "wallet") && BuildConfig.DEBUG)
        if (mode == "guest" || mode == "split") {
            tap("My Account")
            find(hasText("Sign out") or hasText("Get OTP"))
            if (ui.onAllNodesWithText("Sign out").fetchSemanticsNodes().isNotEmpty()) {
                find(hasText("Sign out")).performScrollTo().performClick()
                find(hasText("Get OTP"))
            }
            tap("Home")
        }
        if (mode != "guest") {
            signIn(if (mode == "split") "9999999103" else "9999999101")
            if (mode == "split") find(hasText("Wallet balance   ₹50"))
            tap("Home")
        }
        city("From", "Madras")
        city("To", "Bangalore")
        pickCalendarDay(requireNotNull(args.getString("day")))
        capture("home")
        tap("Search buses")
        find(hasText("GDS Demo Testpampa") and hasText("₹210"))
        capture("results")
        find(hasText("GDS Demo Testpampa") and hasText("₹210")).performClick()
        find(hasContentDescription("Seat ", substring = true) and isEnabled()).performClick()
        find(hasText("Select boarding & dropping"))
        capture("seats")
        find(hasContentDescription("Price breakup")).performClick()
        find(hasText("Price breakup"))
        capture("fare")
        ui.onAllNodesWithText("Select boarding & dropping").onLast().performClick()
        find(hasText("Vellore"))
        capture("boarding")
        find(hasText("Vellore")).performClick()
        tap("Anand Rao Circle")
        tap("Proceed")
        find(hasText("View details"))
        capture("passengers")
        tap("View details")
        find(hasText("Booking details"))
        capture("details")
        find(hasContentDescription("Close Booking details")).performClick()
        if (mode == "contactOnly") {
            find(hasSetTextAction() and hasText("9999999101"))
            find(hasSetTextAction() and hasText("test@example.com"))
            find(isToggleable() and hasText("Remember phone and email on this device"))
                .assertIsOn().performScrollTo().performClick().assertIsOff()
            return
        }
        find(hasSetTextAction() and hasText("Mobile number")).performTextReplacement("9999999101")
        find(hasSetTextAction() and hasText("Email address")).performTextReplacement("test@example.com")
        if (args.getString("remember") == "yes") {
            val save = find(isToggleable() and hasText("Remember phone and email on this device"))
            save.performScrollTo()
            if (ui.onAllNodes(isToggleable() and isOn() and hasText("Remember phone and email on this device"))
                    .fetchSemanticsNodes().isEmpty()) save.performClick()
            save.assertIsOn()
        }
        find(hasText("Add new passenger")).performScrollTo().performClick()
        find(hasText("Full name"))
        capture("rider")
        fill("Full name", "Test Rider")
        fill("Age in years", "28")
        find(hasText("Male")).performScrollTo().performClick()
        find(hasText("Add to passengers list") and isEnabled()).performScrollTo().performClick()
        if (!gateway || mode == "split")
            find(isToggleable() and hasText("Use available wallet balance"))
                .performScrollTo()
                .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
                .assertIsOn()
        args.getString("coupon")?.let { code ->
            find(hasText("Browse offers")).performScrollTo().performClick()
            tap("Flat savings")
            find(hasText(code)).performScrollTo().performClick()
            find(hasText("Apply code")).performScrollTo().performClick()
            find(hasText("Payable   ₹185"))
        }
        find(hasText("Hold seats & review")).assertIsEnabled().performClick()
        find(hasText("Fare breakdown"))
        capture("review")
        if (gateway) {
            find(hasText(if (mode == "split") "Pay with wallet" else "Continue to Cashfree") and isEnabled()).performClick()
            // The test operator completes the hosted sandbox payment.
            ui.waitUntil(180000) {
                ui.onAllNodes(hasText("Booking confirmed"))
                    .fetchSemanticsNodes(atLeastOneRootRequired = false)
                    .isNotEmpty()
            }
        } else find(hasText("Pay with wallet") and isEnabled()).performClick()
        find(hasText("Booking confirmed"))
        if (args.getString("verifyHistory") == "yes") {
            // Never select another confirmed trip when the test account already has bookings.
            val reference = find(hasText("AIB-", substring = true)).fetchSemanticsNode()
                .config[androidx.compose.ui.semantics.SemanticsProperties.Text]
                .first { it.text.startsWith("AIB-") }.text
            capture("confirmation")
            tap("Boarding")
            find(hasText("Find on map")).assertExists()
            capture("boarding-tab")
            tap("Updates")
            find(hasText("Refresh status")).assertExists()
            tap("Ticket")
            find(hasText("Booking confirmed")).assertExists()
            find(hasContentDescription("Back")).performClick()
            tap("Bookings")
            val card = find(hasTestTag("live-booking") and hasText("Confirmed") and
                hasText(reference, substring = true)).performScrollTo()
            capture("bookings")
            find(hasText("Boarding point") and hasAnyAncestor(hasTestTag("live-booking") and
                hasText(reference, substring = true))).performClick()
            find(hasText("Find on map")).assertExists()
            tap("Close")
            card.performClick()
            find(hasText(reference)).assertExists()
            find(hasText("View PDF") and isEnabled())
            find(hasText("View ticket details")).performScrollTo().performClick()
            find(hasContentDescription("Copy PNR"))
            capture("ticket")
            find(hasContentDescription("Close ticket")).performClick()
        }
        find(hasText("Review cancellation") and isEnabled()).performScrollTo().performClick()
        tap("Cancel ticket")
        find(hasText("Booking cancelled"))
        ui.waitUntil(210000) {
            ui.onAllNodes(hasText("COMPLETED", substring = true)).fetchSemanticsNodes().size == (if (mode == "split") 2 else 1)
        }
    }

    private fun modules() {
        Assume.assumeTrue(
            BuildConfig.DEBUG &&
                InstrumentationRegistry.getArguments().getString("uat") == "modules"
        )
    }

    @Test
    fun ticketPreview() {
        modules()
        signIn()
        tap("Bookings")
        tap("Cancelled")
        find(hasTestTag("live-booking"))
        find(hasTestTag("live-booking") and hasText("Cancelled")).performClick()
        find(hasContentDescription("Back")).assertExists()
        find(hasText("View ticket details")).performScrollTo().performClick()
        find(hasContentDescription("Copy PNR"))
        find(hasText("Share your ticket") and isEnabled())
        capture("ticket")
        find(hasContentDescription("Close ticket")).performClick()
        find(hasText("View PDF") and isEnabled()).performScrollTo().performClick()
        find(hasContentDescription("Ticket page ", substring = true))
        find(hasText("Share PDF")).assertIsEnabled()
        find(hasText("Download PDF")).assertIsEnabled()
        find(hasContentDescription("Close PDF")).performClick()
    }

    @Test
    fun people() {
        modules()
        signIn()
        tap("Personal information")
        find(hasText("First name") and hasSetTextAction())
        find(hasText("Contact email") and hasSetTextAction()).performScrollTo()
        ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }
        tap("Saved passengers")
        find(hasText("Add new passenger") and isEnabled()).performClick()
        val id = "Uat " + java.util.UUID.randomUUID().toString().filter { it.isLetter() }.take(8)
        fill("Passenger name", id)
        tap("Female")
        fill("Age in years", "26")
        find(hasText("Save passenger") and isEnabled()).performScrollTo().performClick()
        find(hasContentDescription("Edit " + id) and isEnabled()).performClick()
        find(hasSetTextAction() and hasText("Age in years")).performTextReplacement("27")
        find(hasText("Save passenger") and isEnabled()).performScrollTo().performClick()
        find(hasText("27 years", substring = true))
        find(hasContentDescription("Remove " + id) and isEnabled()).performClick()
        tap("Remove")
        ui.waitUntil(8000) { ui.onAllNodesWithText(id).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun searchAndFilter() {
        modules()
        city("From", "Madras")
        city("To", "Bangalore")
        pickCalendarDay(requireNotNull(InstrumentationRegistry.getArguments().getString("day")))
        tap("Search buses")
        find(hasText("GDS Demo Testpampa"))
        tap("Sort & Filter")
        capture("sort")
        ui.onAllNodesWithText("Lowest fare").onLast().performClick()
        tap("Bus type")
        capture("filters")
        ui.onAllNodesWithText("Sleeper").onLast().performClick()
        tap("Show 1 bus")
        find(hasText("GDS Demo Testpampa") and hasText("₹210")).performClick()
        find(hasTestTag("journey-summary")).performTouchInput { swipeUp() }
        find(hasText("Cancellation policy"))
        capture("policy")
        ui.onAllNodes(hasText("Bus route") and hasClickAction()).onLast().performClick()
        ui.onAllNodes(hasText("Boarding points") and hasClickAction()).onLast().performClick()
        find(hasText("Vellore"))
        capture("stops")
        find(hasContentDescription("Close Journey details")).performClick()
        tap("Seat guide")
        tap("Got it")
        find(hasContentDescription("Seat ", substring = true) and isEnabled()).performClick()
        find(hasText("Select boarding & dropping")).assertIsEnabled()
    }

    @Test
    fun pullToRefreshAndWallet() {
        modules()
        signIn()
        find(hasText("Wallet balance", substring = true)).performClick()
        find(hasText("Available wallet balance"))
        find(hasText("Transaction history"))
        find(hasContentDescription("Refresh wallet")).performClick()
        ui.waitForIdle()
        find(hasContentDescription("Back")).performClick()
        tap("Bookings")
        // Verify pull-to-refresh while loading / loaded and across filters
        find(hasTestTag("trip-list")).performTouchInput { swipeDown() }
        ui.waitForIdle()
        find(hasContentDescription("Filter bookings")).performClick()
        find(hasText("Booking status"))
        ui.onAllNodesWithText("Cancelled").onLast().performClick()
        tap("Apply")
        find(hasText("Cancelled bookings"))
        find(hasTestTag("trip-list")).performTouchInput { swipeDown() }
        ui.waitForIdle()
        find(hasContentDescription("Refresh trips")).performClick()
        ui.waitForIdle()
    }

    @Test
    fun guestBookingsAndHelp() {
        modules()
        signIn()
        capture("account")
        find(hasText("Wallet balance", substring = true)).performClick()
        find(hasText("Available wallet balance"))
        capture("wallet")
        find(hasContentDescription("Back")).performClick()
        find(hasText("Sign out")).performScrollTo().performClick()
        find(hasText("Get OTP"))
        tap("Offers")
        find(hasText("Offers"))
        capture("offers")
        tap("Help")
        find(hasText("FAQ"))
        tap("Paid but waiting for a ticket?")
        find(hasText("Check the latest booking status", substring = true))
        capture("help")
        tap("Bookings")
        find(hasText("You have no upcoming trips.", substring = true))
        find(hasText("Book now")).assertExists()
        find(hasText("Sign in to view synced bookings")).assertExists()
        find(hasTestTag("trip-list")).performTouchInput { swipeDown() }
        ui.waitForIdle()
        capture("empty-bookings")
        tap("Book now")
        find(hasText("Search buses"))
    }
}

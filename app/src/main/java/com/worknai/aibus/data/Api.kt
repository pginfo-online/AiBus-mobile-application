package com.worknai.aibus.data

import com.worknai.aibus.domain.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import retrofit2.http.*

@Serializable
data class Envelope<T>(private val success: Boolean, private val data: T? = null) {
    fun value(): T = checkNotNull(data.takeIf { success })
}

@Serializable
data class SupportReply(val authorType: String, val message: String)

@Serializable
data class SupportRequest(
    val id: String,
    val ticketNumber: String,
    val subject: String,
    val description: String,
    val status: String,
    val replies: List<SupportReply> = emptyList(),
)

interface Api {
    @POST("bookings/lookup")
    suspend fun lookup(@Body body: Map<String, String>): Envelope<Trip>

    @POST("support/tickets")
    suspend fun createRequest(@Body body: Map<String, String>): Envelope<SupportRequest>

    @GET("support/tickets")
    suspend fun requests(): Envelope<List<SupportRequest>>

    @GET("support/tickets/{id}")
    suspend fun request(@Path("id") id: String): Envelope<SupportRequest>

    @POST("support/tickets/{id}/reply")
    suspend fun reply(@Path("id") id: String, @Body body: Map<String, String>): Envelope<SupportReply>

    @GET("cities") suspend fun cities(@Query("q") q: String): Envelope<List<City>>

    @GET("search") suspend fun search(@QueryMap query: Map<String, String>): Envelope<Results>

    @GET("buses/{bus}/chart")
    suspend fun chart(@Path("bus") bus: Int, @QueryMap query: Map<String, String>): Envelope<Chart>

    @POST("auth/otp/send") suspend fun send(@Body body: Map<String, String>): Envelope<JsonObject>

    @POST("auth/otp/verify") suspend fun login(@Body body: Map<String, String>): Envelope<Login>

    @POST("auth/login") suspend fun password(@Body body: Map<String, String>): Envelope<Login>

    @POST("auth/refresh") suspend fun refresh(@Body body: Map<String, String>): Envelope<Tokens>

    @POST("auth/logout") suspend fun logout(@Body body: Map<String, String>): JsonObject

    @GET("users/profile") suspend fun profile(): Envelope<JsonObject>

    @GET("users/wallet") suspend fun wallet(): Envelope<WalletInfo>

    @GET("holds/{id}") suspend fun held(@Path("id") id: String): Envelope<JsonObject>

    @GET("offers")
    suspend fun offers(
        @Query("page") page: Int,
        @Query("type") type: String?,
        @Query("q") q: String? = null,
        @Query("sort") sort: String? = null,
    ): OfferPage

    @GET("offers/my-savings")
    suspend fun offersSummary(): Envelope<OffersSummary>

    @GET("offers/{code}") suspend fun offer(@Path("code") code: String): Envelope<Offer>

    @POST("offers/validate") suspend fun validate(@Body body: JsonObject): Envelope<Discount>

    @PATCH("users/profile") suspend fun updateProfile(@Body data: JsonObject): Envelope<JsonObject>

    @PATCH("users/passengers/{id}")
    suspend fun editPassenger(
        @Path("id") id: String,
        @Body data: JsonObject,
    ): Envelope<SavedPassenger>

    @DELETE("users/passengers/{id}")
    suspend fun removePassenger(@Path("id") id: String): Envelope<JsonObject>

    @GET("tickets/number/{number}")
    suspend fun byNumber(@Path("number") number: String): Envelope<IssuedTicket>

    @GET("tickets/booking/{id}") suspend fun ticket(@Path("id") id: String): Envelope<IssuedTicket>

    @Streaming
    @GET("tickets/booking/{id}/pdf")
    suspend fun pdf(@Path("id") id: String): okhttp3.ResponseBody

    @GET("users/passengers") suspend fun passengers(): Envelope<List<SavedPassenger>>

    @POST("users/passengers")
    suspend fun savePassenger(
        @Header("Idempotency-Key") key: String,
        @Body data: JsonObject,
    ): Envelope<SavedPassenger>

    @POST("holds")
    suspend fun hold(
        @Header("Idempotency-Key") key: String,
        @Body body: HoldRequest,
    ): Envelope<Hold>

    @POST("bookings/checkout-session")
    suspend fun checkout(
        @Header("Idempotency-Key") key: String,
        @Body body: JsonObject,
    ): Envelope<Session>

    @POST("payments/intent")
    suspend fun startPayment(
        @Header("Idempotency-Key") key: String,
        @Body body: Map<String, String>,
    ): Envelope<Payment>

    @POST("payments/resume") suspend fun resume(@Body body: Verification): Envelope<Payment>

    @POST("payments/qr")
    suspend fun createDynamicQr(@Body body: JsonObject): Envelope<DynamicQrResponse>

    @GET("payments/options")
    suspend fun paymentOptions(
        @Query("amount") amount: Double? = null,
        @Query("bookingId") bookingId: String? = null,
    ): Envelope<PaymentOptionsResult>

    @POST("payments/verify")
    suspend fun verify(
        @Header("Idempotency-Key") key: String,
        @Body body: Verification,
    ): Envelope<JsonObject>

    @GET("bookings/my-bookings")
    suspend fun history(
        @Query("cursor") cursor: String?,
        @Query("filter") filter: String?,
        @Query("limit") limit: Int = 20,
        @Query("q") q: String? = null,
    ): Envelope<History>

    @GET("bookings/{id}") suspend fun trip(@Path("id") id: String): Envelope<Trip>

    @GET("cancellations/{id}/check") suspend fun quote(@Path("id") id: String): Envelope<Quote>

    @POST("cancellations/{id}")
    suspend fun cancel(
        @Path("id") id: String,
        @Header("Idempotency-Key") key: String,
        @Body body: JsonObject,
    ): Envelope<JsonObject>
}

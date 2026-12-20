package com.vpnclient.app.data.api.models

import com.google.gson.annotations.SerializedName

data class LoginRequest(
    @SerializedName("username") val username: String,
    @SerializedName("password") val password: String
)

data class SendRegisterOtpRequest(
    @SerializedName("email") val email: String,
    @SerializedName("password") val password: String
)

data class SendRegisterOtpResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("otp_required") val otpRequired: Boolean = true,
    @SerializedName("message") val message: String? = null,
    @SerializedName("error") val error: String? = null
)

data class RegisterRequest(
    @SerializedName("email") val email: String,
    @SerializedName("password") val password: String,
    @SerializedName("otp_code") val otpCode: String? = null,
    @SerializedName("require_otp") val requireOtp: Boolean? = null,
    @SerializedName("first_name") val firstName: String? = null,
    @SerializedName("referral_code") val referralCode: String? = null
)

data class RegisterResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("data") val data: WorkerSubscriptionData? = null,
    @SerializedName("message") val message: String? = null,
    @SerializedName("error") val error: String? = null
)

data class WorkerLoginResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("data") val data: WorkerSubscriptionData?,
    @SerializedName("error") val error: String?
)

data class WorkerSubscriptionData(
    @SerializedName("sub_url") val subUrl: String?,
    @SerializedName("expire_date") val expireDate: String?,
    @SerializedName("title") val title: String?,
    @SerializedName("email") val email: String? = null,
    @SerializedName("username") val username: String? = null
)

data class RenewalRequest(
    @SerializedName("username") val username: String,
    @SerializedName("plan_id") val planId: String,
    @SerializedName("plan_title") val planTitle: String,
    @SerializedName("amount") val amount: Long,
    @SerializedName("tracking_code") val trackingCode: String,
    @SerializedName("receipt_base64") val receiptBase64: String? = null,
    @SerializedName("note") val note: String = ""
)

data class RenewalResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("order_number") val orderNumber: String? = null,
    @SerializedName("order_id") val orderId: Long? = null,
    @SerializedName("message") val message: String? = null,
    @SerializedName("error") val error: String? = null
)

// --- Full-Stack Renewal Architecture Models ---

data class RenewInfoResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("data") val data: RenewInfoData?,
    @SerializedName("error") val error: String?
)

data class RenewInfoData(
    @SerializedName("plans") val plans: List<RenewalPlanDto>,
    @SerializedName("traffic_packs") val trafficPacks: List<TrafficPackDto>? = null,
    @SerializedName("ref_code") val refCode: String? = null,
    @SerializedName("card_info") val cardInfo: CardInfoDto,
    @SerializedName("wallet_balance") val walletBalance: Long,
    @SerializedName("trial_used") val trialUsed: Boolean = false,
    @SerializedName("can_claim_trial") val canClaimTrial: Boolean = false,
    @SerializedName("subscription") val subscription: SubscriptionStatusDto,
    @SerializedName("pending_order") val pendingOrder: PendingOrderDto?
)

data class TrafficPackDto(
    @SerializedName("id") val id: String,
    @SerializedName("title") val title: String,
    @SerializedName("traffic_gb") val trafficGb: Int,
    @SerializedName("price") val price: Long,
    @SerializedName("tag") val tag: String? = null
)

data class RenewalPlanDto(
    @SerializedName("id") val id: String,
    @SerializedName("plan_key") val planKey: String,
    @SerializedName("title") val title: String,
    @SerializedName("traffic") val traffic: String,
    @SerializedName("traffic_gb") val trafficGb: Int,
    @SerializedName("duration_days") val durationDays: Int,
    @SerializedName("price") val price: Long,
    @SerializedName("tag") val tag: String?
)

data class CardInfoDto(
    @SerializedName("card_number") val cardNumber: String,
    @SerializedName("card_name") val cardName: String
)

data class SubscriptionStatusDto(
    @SerializedName("username") val username: String,
    @SerializedName("email") val email: String? = null,
    @SerializedName("ref_code") val refCode: String? = null,
    @SerializedName("title") val title: String?,
    @SerializedName("expire_date") val expireDate: String?,
    @SerializedName("is_active") val isActive: Boolean,
    @SerializedName("is_expired") val isExpired: Boolean,
    @SerializedName("telegram_id") val telegramId: String?
)

data class PendingOrderDto(
    @SerializedName("order_id") val orderId: Long,
    @SerializedName("order_number") val orderNumber: String,
    @SerializedName("amount") val amount: Long,
    @SerializedName("status") val status: String,
    @SerializedName("created_at") val createdAt: String?
)

data class OrderRenewRequest(
    @SerializedName("username") val username: String,
    @SerializedName("plan_id") val planId: String,
    @SerializedName("payment_method") val paymentMethod: String, // "wallet" or "card"
    @SerializedName("tracking_code") val trackingCode: String? = null,
    @SerializedName("receipt_base64") val receiptBase64: String? = null,
    @SerializedName("note") val note: String? = null,
    @SerializedName("coupon_code") val couponCode: String? = null,
    @SerializedName("use_wallet") val useWallet: Boolean = false,
    @SerializedName("type") val type: String? = null
)

data class CouponValidateRequest(
    @SerializedName("code") val code: String,
    @SerializedName("plan_id") val planId: String,
    @SerializedName("username") val username: String? = null
)

data class CouponValidateResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("data") val data: CouponData? = null,
    @SerializedName("error") val error: String? = null
)

data class CouponData(
    @SerializedName("code") val code: String,
    @SerializedName("discount_amount") val discountAmount: Long,
    @SerializedName("final_amount") val finalPrice: Long,
    @SerializedName("message") val message: String? = null
)

data class OrderRenewResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("payment_method") val paymentMethod: String?,
    @SerializedName("is_approved") val isApproved: Boolean?,
    @SerializedName("order_id") val orderId: Long?,
    @SerializedName("order_number") val orderNumber: String?,
    @SerializedName("status") val status: String?,
    @SerializedName("new_expire_date") val newExpireDate: String?,
    @SerializedName("wallet_balance_after") val walletBalanceAfter: Long?,
    @SerializedName("message") val message: String?,
    @SerializedName("error") val error: String?
)

data class OrderStatusResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("data") val data: OrderStatusData?,
    @SerializedName("error") val error: String?
)

data class OrderStatusData(
    @SerializedName("order_id") val orderId: Long,
    @SerializedName("order_number") val orderNumber: String,
    @SerializedName("status") val status: String,
    @SerializedName("is_approved") val isApproved: Boolean,
    @SerializedName("is_pending") val isPending: Boolean,
    @SerializedName("is_cancelled") val isCancelled: Boolean,
    @SerializedName("amount") val amount: Long,
    @SerializedName("plan_name") val planName: String?,
    @SerializedName("expire_date") val expireDate: String?,
    @SerializedName("is_sub_active") val isSubActive: Boolean,
    @SerializedName("message") val message: String?
)

data class ForgotPasswordRequest(
    @SerializedName("email") val email: String
)

data class ForgotPasswordResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("message") val message: String? = null,
    @SerializedName("error") val error: String? = null
)

data class ResetPasswordRequest(
    @SerializedName("email") val email: String,
    @SerializedName("code") val code: String,
    @SerializedName("password") val password: String
)

data class ResetPasswordResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("message") val message: String? = null,
    @SerializedName("error") val error: String? = null
)

data class AppSyncResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("data") val data: AppSyncData? = null,
    @SerializedName("error") val error: String? = null
)

data class AppSyncData(
    @SerializedName("servers") val servers: List<ServerDto>? = null,
    @SerializedName("ref_code") val refCode: String? = null,
    @SerializedName("wallet_balance") val walletBalance: Long = 0L,
    @SerializedName("trial_used") val trialUsed: Boolean = false,
    @SerializedName("can_claim_trial") val canClaimTrial: Boolean = false,
    @SerializedName("latest_announcement_id") val latestAnnouncementId: Int = 0,
    @SerializedName("subscription") val subscription: AppSyncSubDto? = null
)

data class AnnouncementsResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("data") val data: AnnouncementsData? = null,
    @SerializedName("error") val error: String? = null
)

data class AnnouncementsData(
    @SerializedName("announcements") val announcements: List<AnnouncementDto> = emptyList(),
    @SerializedName("latest_id") val latestId: Int = 0
)

data class AnnouncementDto(
    @SerializedName("id") val id: Int,
    @SerializedName("title") val title: String,
    @SerializedName("body") val body: String,
    @SerializedName("tag") val tag: String? = "اطلاعیه",
    @SerializedName("source") val source: String? = "channel",
    @SerializedName("created_at") val createdAt: String? = null
)

data class TrialClaimRequest(
    @SerializedName("username") val username: String,
    @SerializedName("device_id") val deviceId: String
)

data class TrialClaimResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("message") val message: String? = null,
    @SerializedName("data") val data: TrialClaimData? = null,
    @SerializedName("error") val error: String? = null
)

data class TrialClaimData(
    @SerializedName("sub_url") val subUrl: String? = null,
    @SerializedName("expire_date") val expireDate: String? = null,
    @SerializedName("traffic_gb") val trafficGb: Int = 1,
    @SerializedName("duration_days") val durationDays: Int = 1
)

data class ServerDto(
    @SerializedName("id") val id: String,
    @SerializedName("country_name") val countryName: String,
    @SerializedName("flag_emoji") val flagEmoji: String = "🌐",
    @SerializedName("is_backup") val isBackup: Boolean = false,
    @SerializedName("is_available") val isAvailable: Boolean = true,
    @SerializedName("latency_label") val latencyLabel: String? = null
)

data class AppSyncSubDto(
    @SerializedName("username") val username: String? = null,
    @SerializedName("email") val email: String? = null,
    @SerializedName("sub_url") val subUrl: String? = null,
    @SerializedName("expire_date") val expireDate: String? = null,
    @SerializedName("is_active") val isActive: Boolean = false
)

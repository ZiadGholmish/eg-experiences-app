package eg.seero.feature.hostworkspace.model

import eg.seero.core.catalog.model.ImageDto
import kotlinx.serialization.Serializable

/*
 * The guides of a host's dates (HG-M1): MG-B2's `lookupGuide`, `listDepartureGuides`, `assignDepartureGuide` and
 * `removeDepartureGuide`, MG-B2b's `listHostGuideAssignments`, MGP-B1's `listAvailableSeeroGuides` and
 * `rateGuideAssignment`, and MGV-B1's `reportGuideAssignment`, field for field. Fields added after MG-B2 are nullable or
 * defaulted, so an older server's answer still reads.
 */

/** openapi `HostGuide`: never the invite code, the unavailable days or the account. */
@Serializable
internal data class HostGuideDto(
    val id: String,
    val name: String,
    /**
     * The guide's WhatsApp. Always on a lookup and an OWN request; on a SEERO request only while it is ACCEPTED. The call
     * action is shown only when it is here.
     */
    val phone: String? = null,
    val city: String,
    val languages: List<String> = emptyList(),
    val bio: String? = null,
    val photo: ImageDto? = null,
    /** Since MGP-B1: staff approved them as a Seero guide (the badge). */
    val seeroGuide: Boolean = false,
)

/** openapi `HostGuideAssignment`: one guide asked for one of the host's dates. */
@Serializable
internal data class HostGuideAssignmentDto(
    val id: String,
    val status: String,
    val guide: HostGuideDto,
    /** MG-B2d: ACCEPTED, and the date now overlaps another date the guide accepted (staff moved one). Never says which. */
    val overlap: Boolean = false,
    val assignedAt: String,
    /** PENDING only: when the request lapses. */
    val expiresAt: String? = null,
    val respondedAt: String? = null,
    val endedAt: String? = null,
    /** MGP-B1, [GuideAssignmentKind]; an older server's rows are all OWN. */
    val kind: String = GuideAssignmentKind.OWN,
    /** SEERO: the price the host was shown (fixed once ACCEPTED). OWN: the fee the host entered; null when none. */
    val fee: HostMoneyDto? = null,
    val paidThroughSeero: Boolean = false,
    val rating: HostGuideRatingDto? = null,
)

/** openapi `GuideAssignmentStatus` ("new values may be added": any other reads as ended). */
internal object GuideAssignmentStatus {
    const val PENDING = "PENDING"
    const val ACCEPTED = "ACCEPTED"
    const val DECLINED = "DECLINED"
    const val WITHDRAWN = "WITHDRAWN"
    const val REMOVED = "REMOVED"
    const val EXPIRED = "EXPIRED"
    val KNOWN = setOf(PENDING, ACCEPTED, DECLINED, WITHDRAWN, REMOVED, EXPIRED)
}

/** openapi `GuideAssignmentKind`. */
internal object GuideAssignmentKind {
    const val OWN = "OWN"
    const val SEERO = "SEERO"
}

/** openapi `HostGuideRating`: the host's own rating of the guide on one date. */
@Serializable
internal data class HostGuideRatingDto(
    val stars: Int,
    val note: String? = null,
    val ratedAt: String,
    /** The host may change it until then. */
    val editableUntil: String,
)

/** openapi `AssignGuideRequest`. Nulls are left out of the body (the client's `explicitNulls = false`). */
@Serializable
internal data class AssignGuideRequest(
    val guideId: String,
    val kind: String? = null,
    /** OWN only. */
    val feePiastres: Long? = null,
    /** OWN only; absent: true with a fee, false without. */
    val paidThroughSeero: Boolean? = null,
    /** SEERO only: the day rate the host was shown (PRICE_CHANGED when it is another one now). */
    val expectedDayRatePiastres: Long? = null,
    /** OWN only: the code the guide gave the host (keeps OWN open for an approved Seero guide). */
    val inviteCode: String? = null,
)

/** openapi `SeeroGuideOffer`: a Seero guide free on the host's date. Phone never here. */
@Serializable
internal data class SeeroGuideOfferDto(
    val guide: SeeroGuideCardDto,
    val dayRate: HostMoneyDto,
    val days: Int,
    /** `dayRate` × `days`, the server's: what the host pays when they ask now. */
    val price: HostMoneyDto,
    val rating: GuideRatingSummaryDto = GuideRatingSummaryDto(),
)

/** openapi `SeeroGuideCard`. */
@Serializable
internal data class SeeroGuideCardDto(
    val id: String,
    val name: String,
    val city: String,
    val languages: List<String> = emptyList(),
    val bio: String? = null,
    val photo: ImageDto? = null,
)

/** openapi `GuideRatingSummary`: [average] to one decimal, null with no rating. */
@Serializable
internal data class GuideRatingSummaryDto(
    val average: Double? = null,
    val count: Int = 0,
)

/** openapi `RateGuideRequest`. */
@Serializable
internal data class RateGuideRequest(
    val stars: Int,
    val note: String? = null,
)

/** openapi `ReportGuideRequest`. */
@Serializable
internal data class ReportGuideRequest(
    val reason: String,
    val note: String? = null,
)

/** openapi `GuideReportReason`. */
internal object GuideReportReason {
    const val NO_SHOW = "NO_SHOW"
    const val LATE = "LATE"
    const val BEHAVIOUR = "BEHAVIOUR"
    const val SAFETY = "SAFETY"
    const val OTHER = "OTHER"
    val ALL = listOf(NO_SHOW, LATE, BEHAVIOUR, SAFETY, OTHER)

    /** The only reasons for a guide who left an accepted date late (removed or withdrew under 24 h before it). */
    val LATE_LEAVE = listOf(NO_SHOW, LATE)
}

/** openapi `GuideReportReceipt`: what the host is told after filing; staff's decision is never shown. */
@Serializable
internal data class GuideReportReceiptDto(
    val id: String,
    val guideId: String,
    val reason: String,
    val status: String,
    val createdAt: String,
)

/** openapi `HostGuideAssignmentRow` (`listHostGuideAssignments`), the parts "Your guides" reads. */
@Serializable
internal data class HostGuideAssignmentRowDto(
    val id: String,
    val status: String,
    val guide: HostGuideDto,
    val kind: String = GuideAssignmentKind.OWN,
    val assignedAt: String,
)

/** openapi `HostGuideAssignmentPage`. */
@Serializable
internal data class HostGuideAssignmentPageDto(
    val items: List<HostGuideAssignmentRowDto>,
    val page: Int,
    val size: Int,
    val totalItems: Int,
    val totalPages: Int,
)

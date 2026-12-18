package eg.seero.feature.host.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import eg.seero.core.catalog.model.ImageDto
import eg.seero.core.catalog.presentation.components.InitialAvatar
import eg.seero.core.catalog.presentation.components.TextSkeleton
import eg.seero.core.catalog.presentation.components.Tint
import eg.seero.core.catalog.presentation.components.hostSharedKey
import eg.seero.core.catalog.presentation.media.ViewerMedia
import eg.seero.core.catalog.presentation.media.opensMediaViewer
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.reducedMotion
import eg.seero.core.designsystem.theme.seeroSharedBounds
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.format_pair
import eg.seero.core.localization.generated.resources.host_kind_company
import eg.seero.core.localization.generated.resources.host_kind_person
import eg.seero.core.localization.generated.resources.host_member_since
import eg.seero.core.localization.generated.resources.media_host_photo
import eg.seero.core.localization.generated.resources.trip_host_trips_run
import eg.seero.core.localization.generated.resources.trip_host_verified
import eg.seero.feature.host.model.HostKind
import eg.seero.feature.host.model.HostProfileDto
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/*
 * The host page's own parts (M4-M10); the rating summary is the reviews page's header too (M4-M11). The handoff has no host page: these follow the trip page's host
 * card (avatar, name, verified mark) and reviews, so the card reads as growing into the page.
 */

/**
 * The host page's header: photo, name with the verified mark and role (the part the trip page's host
 * row morphs into, keyed [hostSharedKey]), then "Host company · Member since Sep 2024 · 11 trips run"
 * and the bio. [name] and [avatar] are there before [profile] (from the card the user tapped), so the
 * text shows first; the rest shimmers until the profile answers.
 *
 * [collapse] (0..1, user 2026-12-18) is how far the header has gone up into the pinned bar, which shows the host's
 * small photo and name as it rises: the photo here fades and shrinks a little toward it, so the header reads as moving
 * into the bar. At 0 it is drawn as ever, so the trip page's host row still morphs into it unchanged.
 */
@Composable
internal fun HostHeader(
    slug: String,
    name: String?,
    avatar: String?,
    profile: HostProfileDto?,
    modifier: Modifier = Modifier,
    collapse: () -> Float = { 0f },
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
        Row(
            modifier = Modifier.fillMaxWidth().seeroSharedBounds(hostSharedKey(slug)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.lg),
        ) {
            HostAvatar(name, avatar, profile, collapse)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
                    name?.let {
                        Text(
                            text = it,
                            // A Latin name inside an Arabic page reads in its own direction (see TripStory).
                            style = MaterialTheme.typography.titleLarge.copy(textDirection = TextDirection.Content),
                            modifier = Modifier.weight(1f, fill = false).semantics { heading() },
                        )
                    }
                    if (profile?.verified == true) {
                        Icon(
                            imageVector = SeeroIcons.Verified.filled(),
                            contentDescription = stringResource(Res.string.trip_host_verified),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(SeeroSize.iconMedium),
                        )
                    }
                }
                profile?.role?.let {
                    Text(text = it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (profile == null) {
            TextSkeleton(lines = HEADER_SKELETON_LINES)
        } else {
            Text(
                text = profile.facts(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            profile.bio?.takeIf { it.isNotBlank() }?.let {
                Text(text = it, style = MaterialTheme.typography.bodyMedium, color = SeeroTheme.colors.onSurfaceSecondary)
            }
        }
    }
}

/**
 * The host's photo, which a tap opens full screen when there is one (MV-M3): the profile's own (with its size, LQIP and
 * alt) once it has loaded, the card's URL until then. Without a photo it is the initial, and nothing opens.
 */
@Composable
private fun HostAvatar(
    name: String?,
    avatar: String?,
    profile: HostProfileDto?,
    collapse: () -> Float,
) {
    val reduced = SeeroTheme.reducedMotion
    val photo = profile?.avatar ?: avatar?.let { ImageDto(url = it, width = 0, height = 0) }
    val spoken = name?.let { stringResource(Res.string.media_host_photo, it) }
    val gallery = remember(photo, spoken) { listOfNotNull(photo?.let { ViewerMedia.Photo(it, alt = it.alt ?: spoken) }) }
    val opens =
        if (gallery.isEmpty()) {
            Modifier
        } else {
            // Before clearAndSetSemantics, so "View full screen" stays with "<name>'s photo" (not the initial behind it).
            Modifier.opensMediaViewer(gallery, 0).clearAndSetSemantics { spoken?.let { contentDescription = it } }
        }
    InitialAvatar(
        name = name,
        tint = Tint.Teal,
        size = SeeroSize.avatarLarge,
        image = photo?.url,
        modifier =
            Modifier
                .graphicsLayer {
                    val progress = collapse().coerceIn(0f, 1f)
                    alpha = 1f - progress
                    // Shrinks toward the bar's small photo; under reduce motion it only fades.
                    if (!reduced) {
                        val scale = 1f - progress * (1f - COLLAPSED_AVATAR_SCALE)
                        scaleX = scale
                        scaleY = scale
                    }
                }.testTag(HOST_AVATAR_TAG)
                .then(opens),
    )
}

/** The host's small photo in front of their name in the page's pinned bar, once the header has scrolled up into it. */
@Composable
internal fun HostBarAvatar(
    name: String?,
    avatar: String?,
) {
    InitialAvatar(name = name, tint = Tint.Teal, size = SeeroSize.avatarSmall, image = avatar)
}

/** For tests: the host page's avatar (MV-M3: it opens the full-screen viewer). */
internal const val HOST_AVATAR_TAG = "host_avatar"

/**
 * "Host company · Member since Sep 2024 · 11 trips run". [HostProfileDto.tripsRun] is the host's track
 * record (every trip they have run), not the number of trips listed under the header, so it keeps the
 * trip card's "trips run" wording and the list has its own count. Left out at 0.
 */
@Composable
private fun HostProfileDto.facts(): String {
    val kindLabel = stringResource(if (HostKind.isCompany(kind)) Res.string.host_kind_company else Res.string.host_kind_person)
    val since = memberSince?.let { stringResource(Res.string.host_member_since, SeeroFormat.monthYear(it)) }
    // A host who has not run a trip yet (just approved) has no track record to state.
    val run = tripsRun.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.trip_host_trips_run, it, it) }
    return listOfNotNull(kindLabel, since, run).reduce { line, part -> stringResource(Res.string.format_pair, line, part) }
}

private const val HEADER_SKELETON_LINES = 2

/** How small the header's photo gets as it goes up under the bar, before it has faded out. */
private const val COLLAPSED_AVATAR_SCALE = .7f

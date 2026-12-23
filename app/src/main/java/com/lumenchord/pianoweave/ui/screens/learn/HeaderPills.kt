package com.lumenchord.pianoweave.ui.screens.learn

import androidx.compose.ui.text.buildAnnotatedString
import com.lumenchord.pianoweave.plural
import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.ui.components.wholeWords
import com.lumenchord.pianoweave.ui.theme.SupportRose
import com.lumenchord.pianoweave.ui.components.rememberWindowRoom

import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lumenchord.pianoweave.billing.owedMinutes
import com.lumenchord.pianoweave.ui.components.cardWash
import com.lumenchord.pianoweave.ui.theme.Moods


/**
 * The pill both corner actions share, made of the same stuff as the screen's cards: their surface,
 * their hairline outline and their wash of [accent] from the top, so it reads as a small card of the
 * set rather than a badge laid on the page. Fixed height keeps the two the same size, so swapping one
 * for the other doesn't shift the screen; landscape tightens it as the cards tighten.
 */
@Composable
private fun HeaderPill(
    onClick: () -> Unit,
    description: String,
    accent: Color,
    modifier: Modifier = Modifier,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
    content: @Composable RowScope.() -> Unit
) {
    val isShort = rememberWindowRoom().isShort
    Surface(
        onClick = onClick,
        modifier = modifier
            .height(if (isShort) 26.dp else 28.dp)
            .semantics {
                contentDescription = description
                role = Role.Button
            },
        shape = RoundedCornerShape(percent = 50),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .cardWash(accent)
                .padding(start = 8.dp, end = 10.dp)
                .clearAndSetSemantics { },
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

/**
 * The credits balance with a "+" to open the shop. The number carries the weight and the word stays
 * quiet, so the balance reads at a glance. An owed balance (after a refund of used minutes) turns
 * lamp-oil amber ([Moods.Watch]), never alarm. A balance not known yet (loading, signed out) shows "—".
 */
@Composable
fun CreditsBalancePill(
    credits: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val owed = owedMinutes(credits)
    val shown = if (owed > 0) owed else credits
    val label = when {
        owed > 0 -> plural(R.plurals.pill_credits_owed, owed)
        credits != null -> plural(R.plurals.pill_credits_count, credits)
        else -> str(R.string.credits_unknown, "—")
    }
    val accent = MaterialTheme.colorScheme.secondary
    val numberColor = if (owed > 0) Moods.Watch.light else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f)
    val wordColor = if (owed > 0) Moods.Watch.light.copy(alpha = 0.75f)
    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
    val style = MaterialTheme.typography.labelMedium

    HeaderPill(
        onClick = onClick,
        description = str(R.string.pill_add_credits, if (shown == null) str(R.string.pill_unknown_credits) else label),
        accent = if (owed > 0) Moods.Watch.core else accent,
        borderColor = if (owed > 0) Moods.Watch.core.copy(alpha = 0.35f)
        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
        modifier = modifier
    ) {
        Icon(
            imageVector = Icons.Rounded.MonetizationOn,
            contentDescription = null,
            tint = if (owed > 0) Moods.Watch.core else accent,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(6.dp))
        // The sentence stays whole; the number in it is found by its value and carries the weight
        val number = shown?.toString() ?: "—"
        val quiet = style.copy(fontWeight = FontWeight.Medium).toSpanStyle().copy(color = wordColor)
        val loud = style.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum").toSpanStyle().copy(color = numberColor)
        val at = label.indexOf(number).takeIf { it >= 0 }
        Text(
            text = buildAnnotatedString {
                append(label)
                addStyle(quiet, 0, label.length)
                // Equal-width digits, so the pill keeps its width as the balance changes by a digit
                if (at != null) addStyle(loud, at, at + number.length)
            },
            style = style,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 150.dp)
        )
        Spacer(Modifier.width(5.dp))
        Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(16.dp)
        )
    }
}

/**
 * A developer's balance in place of [CreditsBalancePill]: the server never charges their jobs, so it shows
 * unlimited credits and opens the developer panel instead of the shop.
 */
@Composable
fun DeveloperBalancePill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** The developer's own title, shown in place of "DEV" when the administrator gave one. */
    title: String? = null
) {
    val accent = MaterialTheme.colorScheme.secondary
    val style = MaterialTheme.typography.labelMedium
    HeaderPill(
        onClick = onClick,
        description = (title?.let { "$it, developer account" } ?: "Developer account") +
            ", unlimited credits. Open the developer panel",
        accent = accent,
        modifier = modifier
    ) {
        Icon(
            imageVector = Icons.Rounded.Code,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = "∞",
            style = style.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
            maxLines = 1
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = title ?: "DEV",
            style = style.copy(fontWeight = FontWeight.Bold, letterSpacing = MaterialTheme.typography.labelSmall.letterSpacing),
            color = accent,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 160.dp)
        )
    }
}

/**
 * An unlimited plan's balance in place of [CreditsBalancePill]: its jobs use no credits (up to the server's daily
 * fair-use cap), so the pill says so and opens the shop, where the plan and what's left today are shown.
 */
@Composable
fun UnlimitedBalancePill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.secondary
    HeaderPill(
        onClick = onClick,
        description = str(R.string.pill_unlimited_description),
        accent = accent,
        modifier = modifier
    ) {
        Icon(
            imageVector = Icons.Rounded.AllInclusive,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = str(R.string.shop_unlimited),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 130.dp)
        )
    }
}

/**
 * A title the administrator gave the account, in place of the balance or the Support pill: a star for an honour,
 * the infinity sign when it comes with unlimited transcription. Opens [TitleDialog]. A long title is cut short.
 */
@Composable
fun TitleBalancePill(
    title: String?,
    unlimited: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Gold and a diamond, not the Unlimited plan's colour and infinity: a title is a gift, not a plan
    val accent = com.lumenchord.pianoweave.ui.theme.LocalAppTheme.current.primaryColor
    val shown = title ?: str(R.string.shop_unlimited)
    HeaderPill(
        onClick = onClick,
        description = str(if (unlimited && title != null) R.string.pill_title_description_unlimited else R.string.pill_title_description, shown),
        accent = accent,
        borderColor = accent.copy(alpha = 0.4f),
        modifier = modifier
    ) {
        TitleMark(tint = accent)
        Spacer(Modifier.width(6.dp))
        Text(
            text = shown,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 180.dp)
        )
    }
}

/** A title's mark: a diamond, apart from the Unlimited plan's infinity. */
@Composable
fun TitleMark(tint: Color, size: androidx.compose.ui.unit.Dp = 16.dp) {
    Icon(imageVector = Icons.Rounded.Diamond, contentDescription = null, tint = tint, modifier = Modifier.size(size))
}

/** The invitation to support the app, where the balance would be on servers without billing. */
@Composable
fun SupportPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    HeaderPill(
        onClick = onClick,
        description = str(R.string.pill_support_description),
        accent = SupportRose.core,
        modifier = modifier,
        borderColor = SupportRose.core.copy(alpha = 0.35f)
    ) {
        Icon(
            imageVector = Icons.Rounded.Favorite,
            contentDescription = null,
            tint = SupportRose.core,
            modifier = Modifier.size(14.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = str(R.string.pill_support),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = SupportRose.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 130.dp),
            autoSize = wholeWords(MaterialTheme.typography.labelMedium.fontSize)
        )
    }
}

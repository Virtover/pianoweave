package com.lumenchord.pianoweave.ui.components

import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.theme.PillShape
import com.lumenchord.pianoweave.util.AppLinks
import com.lumenchord.pianoweave.util.LegalChanges
import com.lumenchord.pianoweave.util.openUrl
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import com.lumenchord.pianoweave.AppLanguage
import com.lumenchord.pianoweave.Language
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.billing.APP_LOCALE

/**
 * Advance notice of new Terms and/or a new Privacy Policy ([changes], effective dates in ISO), in one dialog when
 * both change. The Terms promise this notice in the App at least 7 days ahead, so it is shown once per version;
 * any way of closing it counts as seen. The text stays general because a change can be announced without an app
 * release; each document's page lists what changes. [linkToUpcomingPages] is for made-up versions (the debug
 * preview): the buttons then open the fixed "upcoming" pages, as the made-up version pages don't exist.
 */
@Composable
fun TermsChangeDialog(
    changes: LegalChanges,
    onDismiss: () -> Unit,
    linkToUpcomingPages: Boolean = false
) {
    val context = LocalContext.current
    val appTheme = LocalAppTheme.current
    val colorGold = appTheme.primaryColor
    val colorSurface = MaterialTheme.colorScheme.surface
    val colorSlate = MaterialTheme.colorScheme.tertiaryContainer
    // The Terms page has both languages; open the user's one first. The Privacy Policy is in English only.
    // The configuration was forced to English, so the app's own language decides
    val polish = AppLanguage.current == Language.POLISH
    val termsUrl = changes.terms?.let {
        if (linkToUpcomingPages) AppLinks.termsUpcoming(polish) else AppLinks.termsVersion(it, polish)
    }
    val privacyUrl = changes.privacyPolicy?.let {
        if (linkToUpcomingPages) AppLinks.PRIVACY_POLICY_UPCOMING else AppLinks.privacyVersion(it)
    }
    val both = termsUrl != null && privacyUrl != null
    val title = when {
        both -> str(R.string.comp_terms_title_both)
        termsUrl != null -> str(R.string.comp_terms_title_terms)
        else -> str(R.string.comp_terms_title_privacy)
    }

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            DialogSurface(
                light = colorGold,
                modifier = Modifier
                    .fillMaxWidth(0.98f)
                    .wrapContentHeight(),
                shape = RoundedCornerShape(20.dp),
                color = colorSurface,
                border = BorderStroke(1.dp, colorSlate)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    DialogHeader(
                        title = title,
                        icon = Icons.Default.Gavel,
                        onClose = onDismiss,
                        titleColor = colorGold
                    )

                    Text(
                        text = changeNoticeText(changes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 22.sp
                    )

                    Spacer(Modifier.height(4.dp))

                    // With both documents the two read buttons share the row and "Got It" goes below them
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val cell = Modifier.weight(1f).fillMaxHeight()
                        termsUrl?.let { url ->
                            ReadButton(str(R.string.comp_terms_read_terms), colorSlate, cell) { context.openUrl(url) }
                        }
                        privacyUrl?.let { url ->
                            ReadButton(str(if (both) R.string.comp_terms_read_policy else R.string.comp_terms_read_privacy), colorSlate, cell) {
                                context.openUrl(url)
                            }
                        }
                        if (!both) GotItButton(colorGold, appTheme.isLightAccent, cell, onDismiss)
                    }
                    if (both) GotItButton(colorGold, appTheme.isLightAccent, Modifier.fillMaxWidth(), onDismiss)
                }
            }
        }
    }
}

/** The date as the app's language writes it long ("December 23, 2026"). */
private fun formatDate(version: String): String = runCatching {
    LocalDate.parse(version).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(APP_LOCALE))
}.getOrDefault(version)

/**
 * The notice for whichever documents change; the deadline to leave is the earliest change. A change that already
 * took effect (the user didn't open the App during the notice period) is told in the past tense.
 */
private fun changeNoticeText(changes: LegalChanges): String {
    val terms = changes.terms
    val privacy = changes.privacyPolicy
    val today = LocalDate.now(ZoneOffset.UTC).toString()
    if (listOfNotNull(terms, privacy).any { it <= today }) return inEffectNoticeText(terms, privacy, today)
    val earliest = formatDate(listOfNotNull(terms, privacy).min())
    val leave = str(R.string.comp_terms_leave_before, earliest)
    val notice = when {
        terms != null && privacy != null && terms == privacy -> str(R.string.comp_terms_notice_both_same, formatDate(terms))
        terms != null && privacy != null -> str(R.string.comp_terms_notice_both, formatDate(terms), formatDate(privacy))
        terms != null -> str(R.string.comp_terms_notice_terms, formatDate(terms))
        else -> str(R.string.comp_terms_notice_privacy, formatDate(privacy!!))
    }
    return "$notice $leave"
}

/** At least one of the documents is already in effect; the other (if any) may still be upcoming. */
private fun inEffectNoticeText(terms: String?, privacy: String?, today: String): String {
    val both = terms != null && privacy != null
    val termsPast = terms != null && terms <= today
    val privacyPast = privacy != null && privacy <= today
    val what = when {
        both && terms == privacy -> str(
            if (termsPast) R.string.comp_terms_effect_both_same_past else R.string.comp_terms_effect_both_same_future,
            formatDate(terms!!)
        )
        both -> str(
            when {
                termsPast && privacyPast -> R.string.comp_terms_effect_both_past_past
                termsPast -> R.string.comp_terms_effect_both_past_future
                privacyPast -> R.string.comp_terms_effect_both_future_past
                else -> R.string.comp_terms_effect_both_future_future
            },
            formatDate(terms!!), formatDate(privacy!!)
        )
        terms != null -> str(if (termsPast) R.string.comp_terms_effect_terms_past else R.string.comp_terms_effect_terms_future, formatDate(terms))
        else -> str(if (privacyPast) R.string.comp_terms_effect_privacy_past else R.string.comp_terms_effect_privacy_future, formatDate(privacy!!))
    }
    val where = str(if (both) R.string.comp_terms_where_both else if (terms != null) R.string.comp_terms_where_terms else R.string.comp_terms_where_privacy)
    val upcoming = listOfNotNull(terms, privacy).filter { it > today }.minOrNull()
    val leave = if (upcoming != null) str(R.string.comp_terms_leave_upcoming, formatDate(upcoming)) else str(R.string.comp_terms_leave)
    val applies = str(
        when {
            upcoming != null -> R.string.comp_terms_applies_one
            both -> R.string.comp_terms_applies_both
            else -> R.string.comp_terms_applies_it
        }
    )
    val consent = if (terms != null && terms <= today) " " + str(R.string.comp_terms_consent) else ""
    return "$what $where\n\n$applies$consent $leave"
}

@Composable
private fun ReadButton(label: String, borderColor: Color, modifier: Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 46.dp),
        shape = PillShape,
        border = BorderStroke(1.dp, borderColor),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun GotItButton(color: Color, isLightAccent: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 46.dp),
        shape = PillShape,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = color,
            contentColor = if (isLightAccent) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onPrimary
        )
    ) {
        Text(
            text = str(R.string.comp_terms_got_it),
            fontWeight = FontWeight.Black,
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
    }
}

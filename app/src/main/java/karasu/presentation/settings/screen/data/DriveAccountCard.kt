package karasu.presentation.settings.screen.data

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.R
import karasu.i18n.MR

/** What the status line under the account says, and in which tone. */
data class DriveStatus(val text: String, val tone: Tone) {
    enum class Tone { Ok, Waiting, Problem }
}

/**
 * The head of the Google Drive group (round 26): signed out, the Drive mark, one line on what
 * it does and Google's own sign-in button; signed in, the account (picture, name, address) with
 * the last backup's state and the two actions used most. It sits in the group's ink card, so it
 * draws no card of its own.
 */
@Composable
fun DriveAccountCard(
    signedIn: Boolean,
    email: String,
    name: String,
    photo: String,
    status: DriveStatus?,
    busy: Boolean,
    onSignIn: () -> Unit,
    onBackupNow: () -> Unit,
    onRestore: () -> Unit,
) {
    AnimatedContent(
        targetState = signedIn,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "drive_account",
    ) { isSignedIn ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (isSignedIn) {
                SignedIn(email, name, photo, status)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onBackupNow,
                        enabled = !busy,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(MR.strings.drive_backup_now_short), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onRestore,
                        enabled = !busy,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        if (busy) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(stringResource(MR.strings.drive_backup_restore_short), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            } else {
                SignedOut()
                GoogleSignInButton(busy = busy, onClick = onSignIn)
            }
        }
    }
}

@Composable
private fun SignedOut() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_google_drive_logo),
                contentDescription = null,
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(MR.strings.drive_backup),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(MR.strings.drive_backup_signed_out),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SignedIn(email: String, name: String, photo: String, status: DriveStatus?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(52.dp)) {
            val initial = (name.ifBlank { email }).firstOrNull()?.uppercase() ?: "G"
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = initial,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                if (photo.isNotBlank()) {
                    AsyncImage(
                        model = photo,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape),
                    )
                }
            }
            // The Drive mark sits on the picture's edge, on a ring of the card's colour.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(3.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_google_drive_logo),
                    contentDescription = null,
                    modifier = Modifier.size(11.dp),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name.ifBlank { stringResource(MR.strings.drive_backup_account) },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (email.isNotBlank()) {
                Text(
                    text = email,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (status != null) {
                Spacer(Modifier.height(6.dp))
                StatusLine(status)
            }
        }
    }
}

@Composable
private fun StatusLine(status: DriveStatus) {
    val color = when (status.tone) {
        DriveStatus.Tone.Ok -> MaterialTheme.colorScheme.tertiary
        DriveStatus.Tone.Waiting -> MaterialTheme.colorScheme.secondary
        DriveStatus.Tone.Problem -> MaterialTheme.colorScheme.error
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = status.text,
            style = MaterialTheme.typography.labelMedium,
            color = if (status.tone == DriveStatus.Tone.Problem) color else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Google's sign-in button as its branding guidelines draw it: the full-colour G on white (light)
 * or near-black (dark) with Google's own outline and text colours, in the pill shape the
 * guidelines allow, so it matches the app's round buttons without changing Google's mark.
 */
@Composable
private fun GoogleSignInButton(busy: Boolean, onClick: () -> Unit) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val fill = if (dark) Color(0xFF131314) else Color(0xFFFFFFFF)
    val stroke = if (dark) Color(0xFF8E918F) else Color(0xFF747775)
    val text = if (dark) Color(0xFFE3E3E3) else Color(0xFF1F1F1F)
    Surface(
        onClick = onClick,
        enabled = !busy,
        shape = CircleShape,
        color = fill,
        contentColor = text,
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .border(1.dp, stroke, CircleShape),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (busy) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = text)
            } else {
                Image(
                    painter = painterResource(R.drawable.ic_google_g_logo),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(MR.strings.drive_backup_sign_in),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = text,
                maxLines = 1,
            )
        }
    }
}

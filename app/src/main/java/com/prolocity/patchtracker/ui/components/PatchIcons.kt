package com.prolocity.patchtracker.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Adjust
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.SportsBar
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarHalf
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.prolocity.patchtracker.data.PatchType
import com.prolocity.patchtracker.ui.theme.Green40
import com.prolocity.patchtracker.ui.theme.LeagueBlue
import com.prolocity.patchtracker.ui.theme.LeagueGold
import com.prolocity.patchtracker.ui.theme.LeagueGray
import java.io.File

private data class PatchIconSpec(val icon: ImageVector, val color: Color)

private val EIGHT_BALL = PatchIconSpec(Icons.Filled.Adjust, LeagueBlue)
private val NINE_BALL = PatchIconSpec(Icons.Filled.Adjust, Green40)

private val ICON_SPECS: Map<String, PatchIconSpec> = mapOf(
    "division_rep" to PatchIconSpec(Icons.Filled.Groups, LeagueGold),
    "captain" to PatchIconSpec(Icons.Filled.Star, LeagueGold),
    "cocaptain" to PatchIconSpec(Icons.Filled.StarHalf, LeagueGold),

    "on_break_8" to EIGHT_BALL.copy(icon = Icons.Filled.Adjust),
    "break_run_8" to EIGHT_BALL.copy(icon = Icons.Filled.Bolt),
    "mini_slam_8" to EIGHT_BALL.copy(icon = Icons.Filled.LocalFireDepartment),
    "beat_8" to EIGHT_BALL,

    "on_break_9" to NINE_BALL.copy(icon = Icons.Filled.Adjust),
    "break_run_9" to NINE_BALL.copy(icon = Icons.Filled.Bolt),
    "mini_slam_9" to NINE_BALL.copy(icon = Icons.Filled.LocalFireDepartment),
    "shutout_9" to NINE_BALL,
    "beat_9" to NINE_BALL,

    "rackless" to PatchIconSpec(Icons.Filled.Repeat, LeagueBlue),
    "grand_slam" to PatchIconSpec(Icons.Filled.EmojiEvents, LeagueGold),
    // The two Clean Sweeps carry no badge, so the ball's colour is all that separates them in a
    // small slot; both shipped grey, which made them one icon for two patches (ICON_FIXES).
    "clean_sweep" to EIGHT_BALL.copy(icon = Icons.Filled.CleaningServices),
    "clean_sweep_9" to NINE_BALL.copy(icon = Icons.Filled.CleaningServices),
    "first_win" to PatchIconSpec(Icons.Filled.Celebration, LeagueGray),
    "sportsmanship" to PatchIconSpec(Icons.Filled.Handshake, LeagueGray),
    "beat_operator" to PatchIconSpec(Icons.Filled.SportsBar, LeagueGray),
    "mvp" to PatchIconSpec(Icons.Filled.WorkspacePremium, LeagueGold),
    "milestone" to PatchIconSpec(Icons.Filled.MilitaryTech, LeagueGold)
)

private val FALLBACK_SPEC = PatchIconSpec(Icons.Filled.WorkspacePremium, LeagueGray)

/** Whether [iconKey] resolves to a spec, so a seed can never fall back to the generic icon. */
internal fun hasIconSpec(iconKey: String?): Boolean = iconKey != null && ICON_SPECS.containsKey(iconKey)

/**
 * The smallest icon that still draws a bundled patch photo. Below it the photo is a coloured smudge
 * the eye cannot separate: the 8-ball and 9-ball "I Beat a 7" patches are the same artwork apart
 * from the ball, and a score badge ("7") is the only thing that tells them apart at a glance — so a
 * small slot keeps the coloured icon and its badge instead. 32 dp sits between the 24-28 dp
 * picker/list rows and a 40 dp patch-type row, which shows the real patch.
 */
const val BUNDLED_PHOTO_MIN_SIZE_DP = 32f

/** Whether an icon this large should draw the catalog's bundled patch photo. */
fun usesBundledPhoto(sizeDp: Float): Boolean = sizeDp >= BUNDLED_PHOTO_MIN_SIZE_DP

@Composable
fun PatchTypeIcon(patchType: PatchType, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    PatchIcon(
        name = patchType.name,
        iconKey = patchType.iconKey,
        badgeText = patchType.badgeText,
        imagePath = patchType.imagePath,
        modifier = modifier,
        size = size
    )
}

@Composable
fun PatchIcon(
    name: String,
    iconKey: String?,
    badgeText: String?,
    imagePath: String?,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp
) {
    if (!imagePath.isNullOrBlank()) {
        AsyncImage(
            model = File(imagePath),
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
        return
    }

    // The catalog's own artwork, when the league's store photograph exists for this patch and the
    // icon is big enough to read it. No circular mask here: a patch is a pentagon or a rectangle, and
    // clipping it to a circle would cut its corners (and its score badge is embroidered into the
    // artwork already).
    if (usesBundledPhoto(size.value)) {
        BundledPatchPhotos.drawableFor(name)?.let { drawable ->
            Image(
                painter = painterResource(drawable),
                contentDescription = name,
                contentScale = ContentScale.Fit,
                modifier = modifier.size(size)
            )
            return
        }
    }

    val spec = ICON_SPECS[iconKey] ?: FALLBACK_SPEC
    Box(
        modifier = modifier.size(size).clip(CircleShape).background(spec.color),
        contentAlignment = Alignment.Center
    ) {
        if (!badgeText.isNullOrBlank()) {
            // Scale the badge font to the icon size and text length so 4-character
            // badges (e.g. "1000", "20-0") never overflow a small icon.
            val fontSize = when {
                badgeText.length <= 2 -> size.value * 0.42f
                badgeText.length == 3 -> size.value * 0.34f
                else -> size.value * 0.28f
            }.sp
            Text(
                text = badgeText,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Clip,
                style = TextStyle(fontSize = fontSize)
            )
        } else {
            Icon(
                spec.icon,
                contentDescription = name,
                tint = Color.White,
                modifier = Modifier.size(size / 2)
            )
        }
    }
}

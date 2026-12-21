package habits.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DirectionsBike
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Pool
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import habits.app.Celebration
import habits.app.RewardKind
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val WaterBlue = Color(0xFF3D8BD9)
private val ThumbGold = Color(0xFFE0A526)

/**
 * A small card that pops up above the tabs after a log: a picture for the activity (a glass filling for water,
 * a runner for a run, a dumbbell for the gym...), a cheer and what was logged. A thumbs up and confetti when the
 * day's target is reached. It doesn't block the screen: taps pass through, and it goes by itself.
 */
@Composable
fun CelebrationOverlay(c: Celebration, onGone: () -> Unit) {
    LaunchedEffect(c.id) { delay(if (c.done) 2600 else 1900); onGone() }
    val pop = remember(c.id) { Animatable(0.6f) }
    LaunchedEffect(c.id) { pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)) }
    // A plain box with no touch handling, so taps go straight through to the habit underneath (log again, undo).
    Box(
        Modifier.padding(horizontal = 24.dp).fillMaxWidth().graphicsLayer { scaleX = pop.value; scaleY = pop.value }
            .shadow(10.dp, RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surface, RoundedCornerShape(22.dp))
            .testTag("celebration")
            .semantics { liveRegion = LiveRegionMode.Polite; contentDescription = "${c.title} ${c.line}" },
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                if (c.kind == RewardKind.WATER) GlassFilling(c.id) else MovingIcon(c.kind, c.id)
                if (c.done) { Confetti(c.id); ThumbPop(c.id, Modifier.align(Alignment.BottomEnd)) }
            }
            Column(Modifier.weight(1f)) {
                Text(c.title, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text(c.line, fontSize = 15.sp)
            }
        }
    }
}

/** A glass filling up as water pours in from above. */
@Composable
private fun GlassFilling(key: Long) {
    val fill = remember(key) { Animatable(0.1f) }
    val pour = remember(key) { Animatable(1f) }
    LaunchedEffect(key) { fill.animateTo(0.8f, tween(1100, easing = FastOutSlowInEasing)); pour.animateTo(0f, tween(250)) }
    val line = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.size(80.dp)) {
        val w = size.width; val h = size.height
        val top = h * 0.25f; val bottom = h * 0.95f
        val lt = w * 0.22f; val rt = w * 0.78f; val lb = w * 0.30f; val rb = w * 0.70f
        val level = bottom - (bottom - top) * fill.value
        val f = (level - top) / (bottom - top)
        val water = Path().apply {
            moveTo(lt + (lb - lt) * f, level); lineTo(rt + (rb - rt) * f, level); lineTo(rb, bottom); lineTo(lb, bottom); close()
        }
        drawPath(water, WaterBlue)
        // the stream pouring in from the top
        if (pour.value > 0f) drawLine(WaterBlue.copy(alpha = pour.value), Offset(w * 0.5f, 0f), Offset(w * 0.5f, level), strokeWidth = w * 0.06f)
        val glass = Path().apply { moveTo(lt, top); lineTo(lb, bottom); lineTo(rb, bottom); lineTo(rt, top) }
        drawPath(glass, line, style = Stroke(width = w * 0.045f))
    }
}

private fun iconFor(k: RewardKind): ImageVector = when (k) {
    RewardKind.RUN -> Icons.Filled.DirectionsRun
    RewardKind.WALK -> Icons.Filled.DirectionsWalk
    RewardKind.SWIM -> Icons.Filled.Pool
    RewardKind.CYCLE -> Icons.Filled.DirectionsBike
    RewardKind.GYM -> Icons.Filled.FitnessCenter
    RewardKind.STRETCH -> Icons.Filled.SelfImprovement
    RewardKind.SLEEP -> Icons.Filled.Bedtime
    RewardKind.MIND -> Icons.Filled.Spa
    RewardKind.READ -> Icons.Filled.MenuBook
    RewardKind.LEARN -> Icons.Filled.School
    RewardKind.MUSIC -> Icons.Filled.MusicNote
    RewardKind.CREATE -> Icons.Filled.EditNote
    RewardKind.FOOD -> Icons.Filled.Restaurant
    RewardKind.MEDS -> Icons.Filled.Medication
    RewardKind.CARE -> Icons.Filled.Spa
    RewardKind.CLEAN -> Icons.Filled.CleaningServices
    RewardKind.PET -> Icons.Filled.Pets
    RewardKind.MONEY -> Icons.Filled.Savings
    RewardKind.PEOPLE -> Icons.Filled.Favorite
    RewardKind.FAITH -> Icons.Filled.WbSunny
    RewardKind.WORK -> Icons.Filled.TaskAlt
    RewardKind.WATER, RewardKind.STAR -> Icons.Filled.Star
}

/** The activity's picture, moving the way the activity does: runners run in, weights lift, sleep floats, and so on. */
@Composable
private fun MovingIcon(k: RewardKind, key: Long) {
    val t = rememberInfiniteTransition(label = "move")
    val phase by t.animateFloat(0f, 1f, infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Restart), label = "phase")
    val enter = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { enter.animateTo(1f, tween(600, easing = FastOutSlowInEasing)) }
    val wave = sin(phase * 2 * PI).toFloat()
    Icon(
        iconFor(k), contentDescription = null, tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(64.dp).graphicsLayer {
            when (k) {
                RewardKind.RUN, RewardKind.WALK, RewardKind.CYCLE, RewardKind.SWIM, RewardKind.PET -> {
                    translationX = (enter.value - 1f) * 120f; translationY = -kotlin.math.abs(wave) * 10f
                }
                RewardKind.GYM -> translationY = -kotlin.math.abs(wave) * 18f
                RewardKind.SLEEP, RewardKind.MIND, RewardKind.FAITH, RewardKind.STRETCH -> { val s = 1f + wave * 0.06f; scaleX = s; scaleY = s; translationY = wave * 4f }
                RewardKind.READ, RewardKind.LEARN, RewardKind.WORK, RewardKind.CREATE, RewardKind.MUSIC -> rotationZ = wave * 10f
                else -> { val s = 0.6f + 0.4f * enter.value + kotlin.math.abs(wave) * 0.08f; scaleX = s; scaleY = s }
            }
        },
    )
}

@Composable
private fun ThumbPop(key: Long, modifier: Modifier) {
    val s = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { delay(450); s.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessLow)) }
    Icon(Icons.Filled.ThumbUp, contentDescription = null, tint = ThumbGold, modifier = modifier.size(40.dp).graphicsLayer { scaleX = s.value; scaleY = s.value })
}

/** A burst of coloured dots for reaching the day's target. */
@Composable
private fun Confetti(key: Long) {
    val p = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { p.animateTo(1f, tween(1200, easing = FastOutSlowInEasing)) }
    val colours = listOf(ThumbGold, WaterBlue, Color(0xFF3FA56B), Color(0xFFD9534F), MaterialTheme.colorScheme.primary)
    Canvas(Modifier.fillMaxSize()) {
        val c = Offset(size.width / 2, size.height / 2)
        for (i in 0 until 14) {
            val a = i * (2 * PI / 14) + 0.3
            val r = size.minDimension * 0.55f * p.value
            drawCircle(colours[i % colours.size].copy(alpha = 1f - p.value * 0.7f), radius = 5f, center = Offset(c.x + (cos(a) * r).toFloat(), c.y + (sin(a) * r).toFloat()))
        }
    }
}

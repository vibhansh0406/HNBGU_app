package `in`.campusone.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import `in`.campusone.app.domain.model.RegistrationDraft
import `in`.campusone.app.domain.model.RegistrationStep
import `in`.campusone.app.ui.theme.C1Motion
import `in`.campusone.app.ui.theme.C1Radius

/** The same valley becomes the classroom window, then the portrait on the review card. */
@Composable
internal fun RegistrationScene(draft: RegistrationDraft, step: RegistrationStep, reduced: Boolean) {
    val colors = MaterialTheme.colorScheme
    val spec = tween<Float>(if (reduced) 0 else C1Motion.normalMillis)
    val campus by animateFloatAsState(if (draft.campus.isEmpty()) 0f else 1f, spec, label = "campus")
    val room by animateFloatAsState(if (draft.courseId.isEmpty()) 0f else 1f, spec, label = "classroom")
    val card by animateFloatAsState(if (step == RegistrationStep.REVIEW) 1f else 0f, spec, label = "card")
    val river by animateFloatAsState(if (draft.campus.startsWith("Chauras")) 1f else 0f, spec, label = "river")
    val pages by animateFloatAsState(draft.academicYear.toFloat(), spec, label = "notebook")
    Canvas(Modifier.fillMaxWidth().height(104.dp).clip(C1Radius.lg)) {
        val w = size.width
        val h = size.height
        fun rect(c: Color, x: Float, y: Float, width: Float, height: Float) =
            drawRect(c, Offset(w*x, h*y), Size(w*width, h*height))
        drawRect(colors.surfaceContainerHigh)
        withTransform({
            translate(-w * .27f * card, 0f)
            scale(1f - .59f * card, 1f - .22f * card, center)
        }) {
            drawRect(colors.secondaryContainer)
            drawCircle(colors.tertiaryContainer, h*.16f, Offset(w*(.77f-.49f*river), h*.25f))
            fun ridge(c: Color, y: Float, shift: Float) {
                drawPath(Path().apply {
                    moveTo(0f,h)
                    lineTo(0f,y*h)
                    lineTo(.19f*w,(y-.22f)*h)
                    lineTo((.48f+shift)*w,(y+.14f)*h)
                    lineTo(.82f*w,(y-.16f)*h)
                    lineTo(w,y*h)
                    lineTo(w,h)
                    close()
                }, c)
            }
            ridge(colors.primary.copy(alpha=.28f), .43f, river*.14f)
            ridge(colors.primary, .66f, -river*.12f)
            val left = .18f + river*.32f
            val top = 1f - .55f*campus
            rect(colors.surface, left, top, .32f, .46f)
            rect(colors.tertiary, left-.01f, top, .34f, .04f)
            repeat(6) { i ->
                repeat(2) { j ->
                    rect(colors.primary, left+.02f+i*.05f, top+.09f+j*.16f, .028f, .10f)
                }
            }
            rect(colors.surface, .68f, 1f-room, .014f, 1f)
            rect(colors.surface, .05f, 1f-room, .014f, 1f)
            rect(colors.surfaceContainerHighest, 0f, 1f-.23f*room, 1f, .24f)
            val desk = 1.12f-.26f*room
            val specimen = if (draft.courseId.contains("geo")) colors.tertiary else colors.secondary
            val base = (1.32f - .41f * room) * h
            drawPath(Path().apply {
                moveTo(w*.20f,base)
                lineTo(w*.23f,base-h*.16f)
                lineTo(w*.31f,base-h*.22f)
                lineTo(w*.37f,base-h*.12f)
                lineTo(w*.39f,base)
                close()
            }, specimen)
            drawPath(Path().apply {
                moveTo(w*.20f,base)
                lineTo(w*.31f,base-h*.22f)
                lineTo(w*.33f,base)
                close()
            }, colors.onSecondary.copy(alpha=.32f))
            drawLine(colors.surface, Offset(w*.235f,base-h*.05f), Offset(w*.35f,base-h*.13f), 1.dp.toPx())
            rect(colors.tertiary, .52f, desk, .31f, .045f)
            rect(colors.surface, .53f, desk-.025f*pages, .29f, .025f*pages)
            rect(colors.primary, .52f, desk-.025f*pages-.04f, .31f, .04f)
            repeat(draft.semester.coerceIn(0,8)) { i ->
                rect(colors.onPrimary, .54f+i*.031f, desk-.025f*pages-.04f, .009f, .04f)
            }
        }
        repeat(3) { i ->
            rect(colors.primary.copy(alpha=card), .49f, .27f+i*.19f, (.44f-i*.08f)*card, .055f)
        }
    }
}

package dev.appleuikit.glass

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.capsule.ContinuousCapsule
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * One retargetable position animation and one pressed-state animation.
 * A new gesture replaces their targets, so there is no delayed release job
 * or competing selection animation from the previous tap.
 * Labels are fixed foreground content: never scaled, copied or refracted.
 */
@Composable
internal fun LiquidSegments(
    labels: List<String>,
    selected: Int,
    theme: GlassTheme,
    backdrop: LayerBackdrop,
    optics: Boolean,
    onSelect: (Int) -> Unit
) {
    val count = labels.size
    val trackColor = if(theme.dark) Color(0xFF343438) else Color(0xFFE6E6E9)
    val thumbColor = if(theme.dark) Color(0xFF57575D) else Color.White
    if(count==1) {
        Box(Modifier.fillMaxWidth().height(44.dp).background(thumbColor,ContinuousCapsule),
            contentAlignment=Alignment.Center) {
            Text(labels[0],color=theme.text,fontSize=14.sp,fontWeight=FontWeight.Medium)
        }
        return
    }

    val selection by rememberUpdatedState(selected)
    val callback by rememberUpdatedState(onSelect)
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    var held by remember(count) { mutableStateOf(false) }
    var gestureTarget by remember(count) { mutableFloatStateOf(selected.toFloat()) }
    val logicalTarget=(if(held)gestureTarget else selected.toFloat()).coerceIn(0f,(count-1).toFloat())

    // The animation targets are always derived from the latest gesture or the
    // authoritative selected index. Critically damped springs do not overshoot.
    val position by animateFloatAsState(
        targetValue=logicalTarget,
        animationSpec=spring(dampingRatio=1f,stiffness=1000f,visibilityThreshold=.001f),
        label="Segment position"
    )
    val pressProgress by animateFloatAsState(
        targetValue=if(held)1f else 0f,
        animationSpec=spring(dampingRatio=1f,stiffness=1000f,visibilityThreshold=.001f),
        label="Segment press"
    )

    val trackBackdrop = rememberLayerBackdrop()
    val combinedBackdrop = rememberCombinedBackdrop(backdrop,trackBackdrop)

    BoxWithConstraints(
        Modifier.fillMaxWidth().height(44.dp).selectableGroup()
            .pointerInput(count,isLtr) {
                awaitEachGesture {
                    val down=awaitFirstDown(requireUnconsumed=false)
                    val slotWidth=(size.width.toFloat()/count).coerceAtLeast(1f)
                    val logicalX=if(isLtr) down.position.x else size.width-down.position.x
                    val hit=(logicalX/slotWidth).toInt().coerceIn(0,count-1)
                    val slop=viewConfiguration.touchSlop
                    var dragged=false

                    gestureTarget=hit.toFloat()
                    held=true
                    try {
                        while(true) {
                            val event=awaitPointerEvent()
                            val change=event.changes.firstOrNull{it.id==down.id} ?: break
                            if(change.isConsumed) break

                            val delta=change.position-down.position
                            if(!dragged) {
                                if(abs(delta.y)>slop && abs(delta.y)>abs(delta.x)) break
                                if(abs(delta.x)>slop && abs(delta.x)>=abs(delta.y)) dragged=true
                            }
                            if(dragged) {
                                val logicalDx=if(isLtr)delta.x else -delta.x
                                gestureTarget=(hit+logicalDx/slotWidth).coerceIn(0f,(count-1).toFloat())
                            }
                            if(!change.pressed) {
                                change.consume()
                                val target=if(dragged)gestureTarget.roundToInt() else hit
                                if(target!=selection)callback(target)
                                break
                            }
                            if(dragged)change.consume()
                        }
                    } finally {
                        // Also runs when scrolling consumes the gesture, or the
                        // component is recomposed/disposed. Never wait for motion
                        // to finish before releasing the pressed appearance.
                        held=false
                    }
                }
            },
        contentAlignment=Alignment.CenterStart
    ) {
        // Only the track is recorded. In particular neither the lens nor
        // the foreground labels are present in this optical recording.
        Box(Modifier.matchParentSize().then(if(optics)Modifier.layerBackdrop(trackBackdrop) else Modifier)
            .background(trackColor,ContinuousCapsule))

        val slotWidth=maxWidth/count
        val moving=Modifier.graphicsLayer {
            val direction=if(isLtr)1f else -1f
            translationX=position.coerceIn(0f,(count-1).toFloat())*slotWidth.toPx()*direction
        }.width(slotWidth).height(44.dp).padding(3.dp)

        val surface=if(optics) {
            moving.drawBackdrop(
                backdrop=combinedBackdrop,
                shape={ContinuousCapsule},
                effects={
                    val progress=pressProgress.coerceIn(0f,1f)
                    lens(9.dp.toPx()*progress,12.dp.toPx()*progress*(theme.depth/22f).coerceIn(0f,1.3f),
                        chromaticAberration=true)
                },
                highlight={ Highlight.Ambient.copy(alpha=pressProgress.coerceIn(0f,1f)) },
                shadow={ Shadow(alpha=0f) },
                innerShadow={
                    val progress=pressProgress.coerceIn(0f,1f)
                    InnerShadow(radius=4.dp*progress,alpha=.55f*progress)
                },
                layerBlock={
                    val progress=pressProgress.coerceIn(0f,1f)
                    val stretch=(abs(logicalTarget-position)*.12f).coerceAtMost(.12f)*progress
                    scaleX=1f+.27f*progress+stretch
                    scaleY=1f+.27f*progress-stretch*.45f
                },
                onDrawSurface={
                    // Fully solid at rest, transparent while pressed. Keep a
                    // light tint for readability of the fixed foreground labels.
                    drawRect(thumbColor.copy(alpha=1f-.93f*pressProgress.coerceIn(0f,1f)))
                }
            )
        } else {
            // Opaque fallback also tracks the latest selection without press
            // scaling; compatible with older devices and disabled optics.
            moving.background(thumbColor,ContinuousCapsule)
        }
        Box(surface.clearAndSetSemantics {})

        // One stationary foreground label per segment, above all optical layers.
        // No duplicate labels, ripple, graphics scaling or typography animation.
        Row(Modifier.matchParentSize()) {
            labels.forEachIndexed { index,label ->
                Box(Modifier.weight(1f).fillMaxHeight().semantics(mergeDescendants=true) {
                    role=Role.Tab
                    this.selected=index==selected
                    onClick {
                        if(index!=selection)callback(index)
                        true
                    }
                },contentAlignment=Alignment.Center) {
                    Text(label,color=theme.text,fontSize=14.sp,fontWeight=FontWeight.Medium,maxLines=1)
                }
            }
        }
    }
}

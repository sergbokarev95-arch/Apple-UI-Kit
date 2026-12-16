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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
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
 * Labels never move with the capsule. A separate hidden recording of the
 * stationary labels provides real refraction only inside the active lens.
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

    // Activation is derived from the current spring displacement as well as
    // finger contact. Even a quick tap shows the lens while it travels, with
    // no delayed release coroutine and no independently animated shadow.
    fun liquidProgress(): Float = maxOf(
        pressProgress.coerceIn(0f,1f),
        (abs(logicalTarget-position)*1.1f).coerceIn(0f,1f)
    )
    fun stretch(progress: Float): Float =
        (abs(logicalTarget-position)*.20f).coerceAtMost(.18f)*progress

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
        // A self-contained hidden reading layer: same stationary track and
        // text as the visible control, but never the resting or active capsule.
        // alpha(0).layerBackdrop is the recording pattern used by the dock.
        if(optics) {
            Box(Modifier.matchParentSize().clearAndSetSemantics {}
                .alpha(0f).layerBackdrop(trackBackdrop).background(trackColor,ContinuousCapsule)) {
                SegmentLabels(labels,theme,Modifier.matchParentSize())
            }
        }

        Box(Modifier.matchParentSize().background(trackColor,ContinuousCapsule))
        val slotWidth=maxWidth/count
        val moving=Modifier.graphicsLayer {
            val direction=if(isLtr)1f else -1f
            translationX=position.coerceIn(0f,(count-1).toFloat())*slotWidth.toPx()*direction
        }.width(slotWidth).height(44.dp).padding(3.dp)

        // The normal selection is below the labels. Both appearances use
        // exactly the same position; the opaque fill fades as the lens forms.
        val resting=if(optics) moving.graphicsLayer {
            val progress=liquidProgress()
            val stretch=stretch(progress)
            alpha=1f-progress
            scaleX=1f+.27f*progress+stretch
            scaleY=1f+.27f*progress-stretch*.65f
        } else moving

        Box(resting.background(thumbColor,ContinuousCapsule).clearAndSetSemantics {})

        // Never translate or scale the live labels. They remain the stable
        // typography at rest and outside the moving lens.
        SegmentLabels(labels,theme,Modifier.matchParentSize(),selected) { index ->
            if(index!=selection)callback(index)
        }

        if(optics) {
            // The liquid appearance draws above the live labels and samples
            // the independent text recording. At rest it becomes invisible,
            // so no scaled/duplicate text survives the selection animation.
            val lens= moving.graphicsLayer {
                alpha=liquidProgress()
                compositingStrategy=CompositingStrategy.ModulateAlpha
            }.drawBackdrop(
                backdrop=combinedBackdrop,
                shape={ContinuousCapsule},
                effects={
                    val progress=liquidProgress()
                    lens(10.dp.toPx()*progress,14.dp.toPx()*progress*(theme.depth/22f).coerceIn(0f,1.3f),
                        chromaticAberration=true)
                },
                highlight={ Highlight.Default.copy(alpha=liquidProgress()) },
                shadow={ Shadow(alpha=0f) },
                innerShadow={
                    val progress=liquidProgress()
                    InnerShadow(radius=5.dp*progress,alpha=.85f*progress)
                },
                layerBlock={
                    val progress=liquidProgress()
                    val stretch=stretch(progress)
                    scaleX=1f+.27f*progress+stretch
                    scaleY=1f+.27f*progress-stretch*.65f
                },
                onDrawSurface={
                    // Almost clear while moving, to expose real refraction.
                    drawRect(thumbColor.copy(alpha=.07f*liquidProgress()))
                }
            )
            Box(lens.clearAndSetSemantics {})
        }
    }
}

/** Static labels; the optional action is present only on the visible row. */
@Composable
private fun SegmentLabels(
    labels: List<String>,
    theme: GlassTheme,
    modifier: Modifier=Modifier,
    selected: Int=-1,
    onSelect: ((Int)->Unit)?=null
) {
    Row(modifier) {
        labels.forEachIndexed { index,label ->
            val item=Modifier.weight(1f).fillMaxHeight()
            val accessible=if(onSelect!=null) item.semantics(mergeDescendants=true) {
                role=Role.Tab
                this.selected=index==selected
                onClick { onSelect(index); true }
            } else item
            Box(accessible,contentAlignment=Alignment.Center) {
                Text(label,color=theme.text,fontSize=14.sp,fontWeight=FontWeight.Medium,maxLines=1)
            }
        }
    }
}

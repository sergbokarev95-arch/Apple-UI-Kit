package dev.appleuikit.glass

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
import com.kyant.backdrop.catalog.utils.DampedDragAnimation
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.capsule.ContinuousCapsule
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Compact control using the same DampedDragAnimation as the dock.
 * Only one moving capsule. Track and labels are recorded independently of
 * the lens; there is no ripple, independent selection overlay or drop shadow.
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
    val scope = rememberCoroutineScope()
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val animation = remember(scope,count) {
        DampedDragAnimation(
            animationScope=scope,
            initialValue=selected.toFloat(),
            valueRange=0f..(count-1).toFloat(),
            visibilityThreshold=.001f,
            initialScale=1f,
            pressedScale=1.27f,
            onDragStarted={},
            onDragStopped={},
            onDrag={_,_ ->}
        )
    }

    fun choose(index: Int) {
        val target=index.coerceIn(0,count-1)
        animation.animateToValue(target.toFloat())
        if(target!=selection) callback(target)
    }

    LaunchedEffect(selected,animation) {
        if(animation.targetValue!=selected.toFloat()) {
            animation.animateToValue(selected.toFloat())
        }
    }

    val trackBackdrop = rememberLayerBackdrop()
    val combinedBackdrop = rememberCombinedBackdrop(backdrop,trackBackdrop)

    BoxWithConstraints(
        Modifier.fillMaxWidth().height(44.dp).selectableGroup()
            .pointerInput(animation,count,isLtr) {
                // Commit only one selection per gesture. Let vertical motion go
                // to the scrolling parent rather than changing the selection.
                awaitEachGesture {
                    val down=awaitFirstDown(requireUnconsumed=false)
                    val slotWidth=(size.width.toFloat()/count).coerceAtLeast(1f)
                    val logicalX=if(isLtr) down.position.x else size.width-down.position.x
                    val hit=(logicalX/slotWidth).toInt().coerceIn(0,count-1)
                    val slop=viewConfiguration.touchSlop
                    var dragged=false
                    var target=hit.toFloat()
                    var committed=false
                    animation.press()
                    if(hit!=selection) animation.updateValue(target)
                    try {
                        while(true) {
                            val event=awaitPointerEvent()
                            val change=event.changes.firstOrNull{it.id==down.id} ?: break
                            if(change.isConsumed) break
                            val delta=change.position-down.position
                            if(!change.pressed) {
                                if(!dragged && abs(delta.y)>slop && abs(delta.y)>abs(delta.x)) break
                                change.consume()
                                choose(if(dragged) target.roundToInt() else hit)
                                committed=true
                                break
                            }
                            if(!dragged) {
                                if(abs(delta.y)>slop && abs(delta.y)>abs(delta.x)) break
                                if(abs(delta.x)>slop && abs(delta.x)>=abs(delta.y)) dragged=true
                            }
                            if(dragged) {
                                val logicalDx=if(isLtr) delta.x else -delta.x
                                target=(hit+logicalDx/slotWidth).coerceIn(0f,(count-1).toFloat())
                                animation.updateValue(target)
                                change.consume()
                            }
                        }
                    } finally {
                        if(!committed) animation.animateToValue(selection.toFloat())
                    }
                }
            },
        contentAlignment=Alignment.CenterStart
    ) {
        // This is the only layer the lens samples. It never contains the lens.
        Box(Modifier.matchParentSize().then(if(optics)Modifier.layerBackdrop(trackBackdrop) else Modifier)
            .background(trackColor,ContinuousCapsule)) {
            Row(Modifier.fillMaxSize()) {
                labels.forEachIndexed { index,label ->
                    Box(Modifier.weight(1f).fillMaxHeight().semantics(mergeDescendants=true) {
                        role=Role.Tab
                        this.selected=index==selected
                        onClick { choose(index); true }
                    },contentAlignment=Alignment.Center) {
                        Text(label,color=theme.text,fontSize=14.sp,fontWeight=FontWeight.Medium,maxLines=1)
                    }
                }
            }
        }

        val slotWidth=maxWidth/count
        val thumbIndex by remember(animation,count) {
            derivedStateOf { animation.value.roundToInt().coerceIn(0,count-1) }
        }
        val moving=Modifier.graphicsLayer {
            val direction=if(isLtr)1f else -1f
            translationX=animation.value*slotWidth.toPx()*direction
        }.width(slotWidth).height(44.dp).padding(3.dp)

        val surface=if(optics) {
            moving.drawBackdrop(
                backdrop=combinedBackdrop,
                shape={ContinuousCapsule},
                effects={
                    val progress=animation.pressProgress
                    lens(9.dp.toPx()*progress,12.dp.toPx()*progress*(theme.depth/22f).coerceIn(0f,1.3f),
                        chromaticAberration=true)
                },
                highlight={
                    Highlight.Ambient.copy(alpha=animation.pressProgress)
                },
                shadow={ Shadow(alpha=0f) },
                innerShadow={
                    val progress=animation.pressProgress
                    InnerShadow(radius=4.dp*progress,alpha=.55f*progress)
                },
                layerBlock={
                    val velocity=animation.velocity/10f
                    scaleX=animation.scaleX/(1f-(velocity*.75f).coerceIn(-.20f,.20f))
                    scaleY=animation.scaleY*(1f-(velocity*.25f).coerceIn(-.20f,.20f))
                },
                onDrawSurface={
                    // Solid section at rest; fade into the real refracting layer.
                    drawRect(thumbColor.copy(alpha=1f-animation.pressProgress))
                }
            )
        } else {
            moving.graphicsLayer {
                scaleX=animation.scaleX
                scaleY=animation.scaleY
            }.background(thumbColor,ContinuousCapsule)
        }

        Box(surface.clearAndSetSemantics {},contentAlignment=Alignment.Center) {
            // At rest this hides the captured label under the opaque capsule.
            // During a gesture it fades away, leaving only the refracted labels.
            Text(labels[thumbIndex],color=theme.text,fontSize=14.sp,fontWeight=FontWeight.Medium,maxLines=1,
                modifier=Modifier.graphicsLayer { alpha=if(optics)1f-animation.pressProgress else 1f })
        }
    }
}

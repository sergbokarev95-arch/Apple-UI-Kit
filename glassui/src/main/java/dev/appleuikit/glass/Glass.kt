package dev.appleuikit.glass

import android.os.Build
import androidx.compose.animation.core.*
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlin.math.abs
import kotlin.math.tanh
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.*
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import kotlin.math.roundToInt

@Immutable data class GlassTheme(val dark: Boolean, val accent: Color = Color(0xFF007AFF), val enabled: Boolean = true, val blur: Float = 4f, val depth: Float = 22f) {
    val background get() = if (dark) Color.Black else Color(0xFFF2F2F7)
    val card get() = if (dark) Color(0xFF1C1C1E) else Color.White
    val text get() = if (dark) Color.White else Color(0xFF161618)
    val muted get() = if (dark) Color(0xFFAAAAAF) else Color(0xFF65656C)
    val tint get() = if (dark) Color(0xFF17171A).copy(alpha=.56f) else Color.White.copy(alpha=.55f)
}

@Composable fun Modifier.glassSurface(backdrop: LayerBackdrop, theme: GlassTheme, shape: Shape = CircleShape): Modifier {
    return if (theme.enabled && Build.VERSION.SDK_INT >= 33) this.drawBackdrop(
        backdrop = backdrop, shape = { shape },
        effects = { vibrancy(); if (theme.blur > 0) blur(theme.blur.dp.toPx()); if (theme.depth > 0) lens(12.dp.toPx(), theme.depth.dp.toPx()) },
        onDrawSurface = { drawRect(theme.tint) }
    ) else this.clip(shape).background(theme.card).border(1.dp, theme.muted.copy(alpha=.18f), shape)
}


// Original implementation of elastic touch interaction. Inspired by the Apache-2.0
// Backdrop Catalog (Kyant0); no Glasskey code is included.
private class LiquidMotion {
    var pressed by mutableStateOf(false)
    var point by mutableStateOf(Offset.Zero)
    var delta by mutableStateOf(Offset.Zero)
    var velocity by mutableFloatStateOf(0f)
    var bounds by mutableStateOf(IntSize.Zero)
}
@Composable private fun rememberLiquidMotion() = remember { LiquidMotion() }

// Observe rather than consume: ordinary clicks and the existing drag gestures
// retain ownership of input, and scrolling/cancel always clears the press.
private fun Modifier.observeLiquidTouch(motion: LiquidMotion): Modifier =
    this.onSizeChanged { motion.bounds = it }.pointerInput(motion) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            motion.point = down.position
            motion.delta = Offset.Zero
            motion.velocity = 0f
            motion.pressed = true
            var previous = down.position
            var previousTime = down.uptimeMillis
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    val dt = (change.uptimeMillis - previousTime).coerceAtLeast(1L)
                    val instant = ((change.position.x - previous.x) / dt / density / 1.4f).coerceIn(-1f, 1f)
                    motion.velocity = .4f * motion.velocity + .6f * instant
                    motion.point = change.position
                    motion.delta = change.position - down.position
                    previous = change.position
                    previousTime = change.uptimeMillis
                }
            } finally {
                motion.pressed = false
                motion.delta = Offset.Zero
                motion.velocity = 0f
            }
        }
    }

@Composable private fun Modifier.liquidGlow(motion: LiquidMotion, progress: Float, dark: Boolean, center: Offset? = null, intensity: Float = 1f): Modifier {
    return drawWithContent {
        if (progress > .001f && size.minDimension > 0f) {
            val p = (if(center == Offset.Unspecified) Offset(size.width * .5f, size.height * .5f) else center ?: motion.point).let { Offset(it.x.coerceIn(0f,size.width),it.y.coerceIn(0f,size.height)) }
            val a = progress.coerceIn(0f,1f)*intensity.coerceIn(0f,1f)
            val color = if (dark) Color.White else Color(0xFFF9FCFF)
            drawRect(Brush.radialGradient(listOf(color.copy(alpha=.65f*a),color.copy(alpha=.21f*a),Color.Transparent),
                center=p, radius=(size.minDimension*1.35f).coerceAtLeast(1f)))
            drawRect(Color.White.copy(alpha=.07f*a))
        }
        drawContent()
    }
}

@Composable private fun pressProgress(motion: LiquidMotion): Float {
    val progress by animateFloatAsState(if(motion.pressed)1f else 0f,
        spring(dampingRatio=.66f,stiffness=390f),label="liquid press")
    return progress.coerceIn(0f,1f)
}
@Composable private fun elasticVelocity(motion: LiquidMotion): Float {
    val v by animateFloatAsState(motion.velocity,spring(dampingRatio=.73f,stiffness=280f),label="liquid stretch")
    return v.coerceIn(-1f,1f)
}

// The opposite edge is an elastic anchor. Stretch is bounded, continuous,
// and driven by displacement rather than by a translation of the control.
@Composable fun GlassButton(text: String, backdrop: LayerBackdrop, theme: GlassTheme, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val motion=rememberLiquidMotion()
    val progress=pressProgress(motion)
    val dx by animateFloatAsState(if(motion.pressed)motion.delta.x else 0f,spring(.75f,340f),label="stretch x")
    val dy by animateFloatAsState(if(motion.pressed)motion.delta.y else 0f,spring(.75f,340f),label="stretch y")
    val liveTheme=theme.copy(depth=theme.depth*(1f+.15f*progress),blur=theme.blur*(1f-.22f*progress))
    Box(modifier.observeLiquidTouch(motion)
        .graphicsLayer {
            val ux=tanh(dx / (size.width*.42f).coerceAtLeast(1f))
            val uy=tanh(dy / (size.height*.85f).coerceAtLeast(1f))
            // A gentle expansion at rest; a directional stretch around the opposite edge.
            // There is deliberately no translationX or translationY.
            transformOrigin=TransformOrigin(.5f-.46f*ux,.5f-.46f*uy)
            val expansion=4.dp.toPx()/size.height.coerceAtLeast(1f)*progress
            scaleX=1f+expansion+.18f*abs(ux)*progress-.025f*abs(uy)*progress
            scaleY=1f+expansion+.20f*abs(uy)*progress-.025f*abs(ux)*progress
        }
        .glassSurface(backdrop,liveTheme).clip(CircleShape).liquidGlow(motion,progress,theme.dark)
        .clickable(interactionSource=remember { MutableInteractionSource() },indication=null,role=Role.Button,onClick=onClick)
        .heightIn(min=48.dp).padding(horizontal=19.dp,vertical=10.dp),contentAlignment=Alignment.Center) {
        Text(text,color=theme.text,fontSize=16.sp)
    }
}

// Separate optics for a control thumb. The white resting surface fades out
// while an enlarged refracting capsule emerges from the recorded track.
@Composable private fun Modifier.liquidThumb(track: LayerBackdrop, theme: GlassTheme, progress: Float, slider: Boolean): Modifier {
    val p=progress.coerceIn(0f,1f)
    if(!theme.enabled || Build.VERSION.SDK_INT < 33) return clip(CircleShape).background(Color.White)
    return drawBackdrop(
        backdrop=track,
        shape={CircleShape},
        effects={
            val b=7f*(1f-p)+theme.blur*.28f*p
            if(b>.05f) blur(b.dp.toPx())
            if(p>.001f && theme.depth>0f) {
                val strength=(theme.depth/22f).coerceIn(0f,1.3f)
                lens(((if(slider)8f else 5f)*p).dp.toPx(),((if(slider)14f else 10f)*strength*p).dp.toPx())
            }
        },
        onDrawSurface={drawRect(Color.White.copy(alpha=(1f-p*.94f).coerceIn(0f,1f)))}
    )
}

@Composable fun GlassCard(theme: GlassTheme, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(theme.card).padding(16.dp), verticalArrangement=Arrangement.spacedBy(12.dp), content=content)
}

@Composable fun GlassSwitch(checked: Boolean, theme: GlassTheme, backdrop: LayerBackdrop, onChange: (Boolean) -> Unit) {
    val motion=rememberLiquidMotion()
    val progress=pressProgress(motion)
    val velocity=elasticVelocity(motion)
    val currentChecked by rememberUpdatedState(checked)
    val callback by rememberUpdatedState(onChange)
    var dragged by remember { mutableStateOf<Float?>(null) }
    val fraction by animateFloatAsState(dragged ?: if(checked)1f else 0f,spring(.78f,520f),label="switch position")
    val f=fraction.coerceIn(0f,1f)
    val trackColor=lerp(theme.muted.copy(alpha=.35f),Color(0xFF34C759),f)
    val trackBackdrop=rememberLayerBackdrop()
    Box(Modifier.size(64.dp,48.dp).observeLiquidTouch(motion)
        .pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragStart={dragged=if(currentChecked)1f else 0f},
                onDragCancel={dragged=null},
                onDragEnd={val target=dragged; if(target!=null)callback(target>=.5f);dragged=null}
            ){change,amount->
                change.consume()
                dragged=((dragged ?: if(currentChecked)1f else 0f)+amount/20.dp.toPx()).coerceIn(0f,1f)
            }
        }
        .semantics{role=Role.Switch;stateDescription=if(checked)"Включено" else "Выключено"}
        .clickable(interactionSource=remember{MutableInteractionSource()},indication=null){callback(!currentChecked)},
        contentAlignment=Alignment.CenterStart) {
        // The entire recorded rectangle includes the card color and the track;
        // the lens is a sibling, avoiding recursive backdrop rendering.
        Box(Modifier.fillMaxSize().layerBackdrop(trackBackdrop).background(theme.card),contentAlignment=Alignment.Center){
            Box(Modifier.size(64.dp,28.dp).clip(CircleShape).background(trackColor))
        }
        Box(Modifier.offset(x=2.dp+20.dp*f).size(40.dp,24.dp).graphicsLayer {
            val stretch=abs(velocity)*progress
            scaleX=(1f+.46f*progress)*(1f+.20f*stretch)
            scaleY=(1f+.46f*progress)*(1f-.14f*stretch)
        }.liquidThumb(trackBackdrop,theme,progress,false)
            .clip(CircleShape).liquidGlow(motion,progress,theme.dark,Offset.Unspecified,.20f))
    }
}

@Composable fun GlassSlider(value: Float, backdrop: LayerBackdrop, theme: GlassTheme, onChange: (Float) -> Unit) {
    val currentChange by rememberUpdatedState(onChange)
    val motion=rememberLiquidMotion()
    val progress=pressProgress(motion)
    val velocity=elasticVelocity(motion)
    val position by animateFloatAsState(value.coerceIn(0f,1f),spring(.84f,680f),label="slider position")
    val trackBackdrop=rememberLayerBackdrop()
    BoxWithConstraints(Modifier.fillMaxWidth().height(54.dp).observeLiquidTouch(motion)
        .semantics{progressBarRangeInfo=ProgressBarRangeInfo(value,0f..1f);setProgress{currentChange(it.coerceIn(0f,1f));true}}
        .pointerInput(Unit){awaitEachGesture{
            val down=awaitFirstDown(); val inset=20.dp.toPx();val width=(size.width-2*inset).coerceAtLeast(1f)
            fun update(x:Float){currentChange(((x-inset)/width).coerceIn(0f,1f))}
            update(down.position.x);down.consume()
            while(true){val event=awaitPointerEvent();val change=event.changes.firstOrNull{it.id==down.id}?:break
                if(!change.pressed)break
                update(change.position.x);change.consume()
            }
        }},contentAlignment=Alignment.CenterStart) {
        val trackWidth=(maxWidth-40.dp).coerceAtLeast(0.dp)
        val fraction=position.coerceIn(0f,1f)
        Box(Modifier.fillMaxSize().layerBackdrop(trackBackdrop).background(theme.card),contentAlignment=Alignment.CenterStart){
            Box(Modifier.padding(horizontal=20.dp).fillMaxWidth().height(6.dp).clip(CircleShape).background(theme.muted.copy(alpha=.30f)))
            Box(Modifier.offset(x=20.dp).width(trackWidth*fraction).height(6.dp).clip(CircleShape).background(theme.accent))
        }
        Box(Modifier.offset(x=trackWidth*fraction).size(40.dp,24.dp)
            .graphicsLayer {
                val stretch=abs(velocity)*progress
                scaleX=(1f+.48f*progress)*(1f+.23f*stretch)
                scaleY=(1f+.48f*progress)*(1f-.16f*stretch)
            }.liquidThumb(trackBackdrop,theme,progress,true)
            .clip(CircleShape).liquidGlow(motion,progress,theme.dark,Offset.Unspecified,.20f))
    }
}

@Composable fun GlassSearch(value: String, onChange:(String)->Unit, backdrop:LayerBackdrop, theme:GlassTheme, modifier:Modifier=Modifier) {
    BasicTextField(value=value,onValueChange=onChange,singleLine=true,textStyle=TextStyle(color=theme.text,fontSize=17.sp),cursorBrush=SolidColor(theme.accent),
        modifier=modifier.fillMaxWidth().glassSurface(backdrop,theme).heightIn(min=48.dp).padding(horizontal=16.dp,vertical=10.dp),
        decorationBox={ inner -> Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Icon(androidx.compose.material.icons.Icons.Filled.Search,contentDescription="Поиск",tint=theme.muted)
            Box(Modifier.weight(1f)) { if(value.isEmpty()) Text("Поиск компонентов",color=theme.muted); inner() }
            if(value.isNotEmpty()) Text("✕",color=theme.muted,modifier=Modifier.clickable{onChange("")}.padding(6.dp))
        }})
}

@Composable fun GlassSegments(labels: List<String>, selected: Int, theme: GlassTheme, backdrop: LayerBackdrop, onSelect: (Int)->Unit) {
    require(labels.isNotEmpty())
    BoxWithConstraints(Modifier.fillMaxWidth().height(44.dp).clip(CircleShape).background(theme.muted.copy(alpha=.16f))) {
        val width=maxWidth/labels.size
        val offset by animateDpAsState(width*selected, spring(.75f,440f), label="segment")
        Box(Modifier.offset(x=offset).width(width).fillMaxHeight().padding(3.dp).glassSurface(backdrop,theme))
        Row(Modifier.fillMaxSize()) { labels.forEachIndexed{ i,label -> Box(Modifier.weight(1f).fillMaxHeight().clickable(role=Role.Tab){onSelect(i)}.semantics{this.selected=i==selected},contentAlignment=Alignment.Center){Text(label,color=theme.text,fontSize=14.sp)} } }
    }
}

@Composable fun GlassDock(labels: List<String>, icons: List<@Composable ()->Unit>, selected: Int, backdrop: LayerBackdrop, theme: GlassTheme, onSelect: (Int)->Unit, modifier: Modifier=Modifier) {
    require(labels.isNotEmpty() && labels.size==icons.size)
    val callback by rememberUpdatedState(onSelect)
    val motion=rememberLiquidMotion()
    val progress=pressProgress(motion)
    val velocity=elasticVelocity(motion)
    var dragged by remember { mutableStateOf<Float?>(null) }
    BoxWithConstraints(modifier.fillMaxWidth().height(68.dp).observeLiquidTouch(motion).glassSurface(backdrop,theme).padding(4.dp)) {
        val width=maxWidth/labels.size
        val pos by animateDpAsState(width*(dragged ?: selected.toFloat()),spring(.74f,540f),label="dock")
        Box(Modifier.offset(x=pos).width(width).fillMaxHeight().graphicsLayer {
            scaleX=1f+.14f*progress+.13f*abs(velocity)
            scaleY=1f+.07f*progress-.045f*abs(velocity)
        }.glassSurface(backdrop,theme.copy(depth=theme.depth*(1f+.4f*progress),blur=theme.blur*(1f-.4f*progress)))
            .clip(CircleShape).liquidGlow(motion,progress,theme.dark))
        Row(Modifier.fillMaxSize().pointerInput(labels.size) { var x=0f; detectHorizontalDragGestures(onDragStart={x=it.x},onDragCancel={dragged=null},onDragEnd={dragged?.let{callback(it.roundToInt().coerceIn(labels.indices))};dragged=null}) { change, amount -> change.consume(); x+=amount; dragged=(x/(size.width.toFloat()/labels.size)-.5f).coerceIn(0f,(labels.size-1).toFloat()) } }) {
            labels.forEachIndexed { i,label -> Column(Modifier.weight(1f).fillMaxHeight().clickable(role=Role.Tab){callback(i)}.semantics{this.selected=i==selected},horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                CompositionLocalProvider(LocalContentColor provides if(i==selected) theme.accent else theme.text){icons[i]()}; Text(label,fontSize=10.sp,color=if(i==selected)theme.accent else theme.text)
            } }
        }
    }
}

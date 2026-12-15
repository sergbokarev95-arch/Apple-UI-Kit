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

@Composable private fun Modifier.liquidGlow(motion: LiquidMotion, progress: Float, dark: Boolean, center: Offset? = null): Modifier {
    return drawWithContent {
        if (progress > .001f && size.minDimension > 0f) {
            val p = (center ?: motion.point).let { Offset(it.x.coerceIn(0f,size.width),it.y.coerceIn(0f,size.height)) }
            val a = progress.coerceIn(0f,1f)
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

@Composable fun GlassButton(text: String, backdrop: LayerBackdrop, theme: GlassTheme, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val motion=rememberLiquidMotion()
    val progress=pressProgress(motion)
    val dx by animateFloatAsState(if(motion.pressed)motion.delta.x*.22f else 0f,spring(.58f,320f),label="button x")
    val dy by animateFloatAsState(if(motion.pressed)motion.delta.y*.22f else 0f,spring(.58f,320f),label="button y")
    val stretch=elasticVelocity(motion)
    val liveTheme=theme.copy(depth=theme.depth*(1f+.24f*progress),blur=theme.blur*(1f-.28f*progress))
    Box(modifier.observeLiquidTouch(motion)
        .graphicsLayer {
            translationX=dx.coerceIn(-12.dp.toPx(),12.dp.toPx())
            translationY=dy.coerceIn(-9.dp.toPx(),9.dp.toPx())
            scaleX=1f+.09f*progress+.055f*abs(stretch)
            scaleY=1f+.10f*progress-.045f*abs(stretch)
        }
        .glassSurface(backdrop,liveTheme).clip(CircleShape).liquidGlow(motion,progress,theme.dark)
        .clickable(interactionSource=remember { MutableInteractionSource() },indication=null,role=Role.Button,onClick=onClick)
        .heightIn(min=48.dp).padding(horizontal=19.dp,vertical=10.dp),contentAlignment=Alignment.Center) {
        Text(text,color=theme.text,fontSize=16.sp)
    }
}

@Composable fun GlassCard(theme: GlassTheme, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(theme.card).padding(16.dp), verticalArrangement=Arrangement.spacedBy(12.dp), content=content)
}

@Composable fun GlassSwitch(checked: Boolean, theme: GlassTheme, backdrop: LayerBackdrop, onChange: (Boolean) -> Unit) {
    val motion=rememberLiquidMotion()
    val progress=pressProgress(motion)
    val velocity=elasticVelocity(motion)
    val x by animateDpAsState(if(checked)23.dp else 3.dp,spring(.62f,320f),label="switch")
    val track by animateColorAsState(if(checked)Color(0xFF34C759) else theme.muted.copy(alpha=.35f),spring(.8f,400f),label="track")
    // Record ONLY the switch track. The optical thumb is a sibling, never part of its own source.
    val trackBackdrop=rememberLayerBackdrop()
    Box(Modifier.size(54.dp,44.dp).observeLiquidTouch(motion)
        .semantics{role=Role.Switch;stateDescription=if(checked)"Включено" else "Выключено"}
        .clickable(interactionSource=remember{MutableInteractionSource()},indication=null){onChange(!checked)},
        contentAlignment=Alignment.CenterStart) {
        Box(Modifier.size(54.dp,32.dp).layerBackdrop(trackBackdrop).clip(CircleShape).background(track))
        Box(Modifier.offset(x=x).size(28.dp).graphicsLayer {
            translationX=(motion.delta.x*.08f*progress).coerceIn(-3.dp.toPx(),3.dp.toPx())
            scaleX=1f+.28f*progress+.10f*abs(velocity)
            scaleY=1f+.08f*progress-.06f*abs(velocity)
        }.glassSurface(trackBackdrop,theme.copy(depth=theme.depth*(1f+.35f*progress),blur=theme.blur*(1f-.5f*progress)))
            .clip(CircleShape).background(Color.White.copy(alpha=if(theme.enabled).34f else .9f))
            .liquidGlow(motion,progress,theme.dark,Offset(14.dp.value,14.dp.value)))
    }
}

@Composable fun GlassSlider(value: Float, backdrop: LayerBackdrop, theme: GlassTheme, onChange: (Float) -> Unit) {
    val currentChange by rememberUpdatedState(onChange)
    val motion=rememberLiquidMotion()
    val progress=pressProgress(motion)
    val velocity=elasticVelocity(motion)
    val position by animateFloatAsState(value.coerceIn(0f,1f),spring(.88f,850f),label="slider position")
    val trackBackdrop=rememberLayerBackdrop()
    BoxWithConstraints(Modifier.fillMaxWidth().height(54.dp).observeLiquidTouch(motion)
        .semantics{progressBarRangeInfo=ProgressBarRangeInfo(value,0f..1f);setProgress{currentChange(it.coerceIn(0f,1f));true}}
        .pointerInput(Unit){awaitEachGesture{
            val down=awaitFirstDown(); val inset=17.dp.toPx();val width=(size.width-2*inset).coerceAtLeast(1f)
            fun update(x:Float){currentChange(((x-inset)/width).coerceIn(0f,1f))}
            update(down.position.x);down.consume()
            while(true){val event=awaitPointerEvent();val change=event.changes.firstOrNull{it.id==down.id}?:break
                if(!change.pressed)break
                update(change.position.x);change.consume()
            }
        }},contentAlignment=Alignment.CenterStart) {
        val trackWidth=(maxWidth-34.dp).coerceAtLeast(0.dp)
        val fraction=position.coerceIn(0f,1f)
        // Track recording is independent of the thumb. Its colored boundary is actually refracted.
        Box(Modifier.fillMaxWidth().height(32.dp).layerBackdrop(trackBackdrop),contentAlignment=Alignment.CenterStart){
            Box(Modifier.padding(horizontal=17.dp).fillMaxWidth().height(7.dp).clip(CircleShape).background(theme.muted.copy(alpha=.30f)))
            Box(Modifier.offset(x=17.dp).width(trackWidth*fraction).height(7.dp).clip(CircleShape).background(theme.accent))
        }
        Box(Modifier.offset(x=trackWidth*fraction).size(34.dp,26.dp)
            .graphicsLayer {
                scaleX=1f+.48f*progress+.24f*abs(velocity)
                scaleY=1f+.28f*progress-.12f*abs(velocity)
            }.glassSurface(trackBackdrop,theme.copy(depth=theme.depth*(1f+.5f*progress),blur=theme.blur*(1f-.55f*progress)))
            .clip(CircleShape).background(Color.White.copy(alpha=if(theme.enabled).27f else .92f))
            .liquidGlow(motion,progress,theme.dark,Offset(17f,13f)))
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

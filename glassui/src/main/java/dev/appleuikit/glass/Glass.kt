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

@Composable fun GlassButton(text: String, backdrop: LayerBackdrop, theme: GlassTheme, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .93f else 1f, spring(dampingRatio=.52f, stiffness=500f), label="press")
    Box(modifier.graphicsLayer { scaleX = scale; scaleY = scale }
        .glassSurface(backdrop, theme).clip(CircleShape)
        .clickable(interactionSource=interactions, indication=null, role=Role.Button, onClick=onClick)
        .heightIn(min=48.dp).padding(horizontal=19.dp, vertical=10.dp), contentAlignment=Alignment.Center) {
        Text(text, color=theme.text, fontSize=16.sp)
    }
}

@Composable fun GlassCard(theme: GlassTheme, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(theme.card).padding(16.dp), verticalArrangement=Arrangement.spacedBy(12.dp), content=content)
}

@Composable fun GlassSwitch(checked: Boolean, theme: GlassTheme, backdrop: LayerBackdrop, onChange: (Boolean) -> Unit) {
    val x by animateDpAsState(if (checked) 23.dp else 3.dp, spring(.65f, 450f), label="switch")
    val track by animateColorAsState(if (checked) Color(0xFF34C759) else theme.muted.copy(alpha=.35f), label="track")
    Box(Modifier.size(54.dp, 44.dp).semantics { role=Role.Switch; stateDescription=if(checked) "Включено" else "Выключено" }
        .clickable { onChange(!checked) }, contentAlignment=Alignment.CenterStart) {
        Box(Modifier.size(54.dp,32.dp).clip(CircleShape).background(track))
        Box(Modifier.offset(x=x).size(28.dp).glassSurface(backdrop,theme).clip(CircleShape).background(Color.White.copy(alpha=.82f)))
    }
}

@Composable fun GlassSlider(value: Float, backdrop: LayerBackdrop, theme: GlassTheme, onChange: (Float) -> Unit) {
    val currentChange by rememberUpdatedState(onChange)
    BoxWithConstraints(Modifier.fillMaxWidth().height(48.dp)
        .semantics { progressBarRangeInfo=ProgressBarRangeInfo(value,0f..1f); setProgress { currentChange(it.coerceIn(0f,1f)); true } }
        .pointerInput(Unit) { awaitEachGesture {
            val down=awaitFirstDown(); val inset=14.dp.toPx(); val width=(size.width-2*inset).coerceAtLeast(1f)
            fun update(x:Float) { currentChange(((x-inset)/width).coerceIn(0f,1f)) }
            update(down.position.x); down.consume()
            while (true) { val event=awaitPointerEvent(); val change=event.changes.firstOrNull{it.id==down.id} ?: break; update(change.position.x); change.consume(); if (!change.pressed) break }
        } }, contentAlignment=Alignment.CenterStart) {
        val trackWidth=(maxWidth-28.dp).coerceAtLeast(0.dp)
        Box(Modifier.padding(horizontal=14.dp).fillMaxWidth().height(6.dp).clip(CircleShape).background(theme.muted.copy(alpha=.28f)))
        Box(Modifier.offset(x=14.dp).width(trackWidth*value.coerceIn(0f,1f)).height(6.dp).clip(CircleShape).background(theme.accent))
        Box(Modifier.offset(x=trackWidth*value.coerceIn(0f,1f)).size(28.dp).glassSurface(backdrop,theme).clip(CircleShape).background(Color.White.copy(alpha=.55f)))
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
    var dragged by remember { mutableStateOf<Float?>(null) }
    BoxWithConstraints(modifier.fillMaxWidth().height(68.dp).glassSurface(backdrop,theme).padding(4.dp)) {
        val width=maxWidth/labels.size
        val pos by animateDpAsState(width*selected,spring(.7f,350f),label="dock")
        Box(Modifier.offset(x=dragged?.let{width*it} ?: pos).width(width).fillMaxHeight().glassSurface(backdrop,theme))
        Row(Modifier.fillMaxSize().pointerInput(labels.size) { var x=0f; detectHorizontalDragGestures(onDragStart={x=it.x},onDragCancel={dragged=null},onDragEnd={dragged?.let{callback(it.roundToInt().coerceIn(labels.indices))};dragged=null}) { change, amount -> change.consume(); x+=amount; dragged=(x/(size.width.toFloat()/labels.size)-.5f).coerceIn(0f,(labels.size-1).toFloat()) } }) {
            labels.forEachIndexed { i,label -> Column(Modifier.weight(1f).fillMaxHeight().clickable(role=Role.Tab){callback(i)}.semantics{this.selected=i==selected},horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                CompositionLocalProvider(LocalContentColor provides if(i==selected) theme.accent else theme.text){icons[i]()}; Text(label,fontSize=10.sp,color=if(i==selected)theme.accent else theme.text)
            } }
        }
    }
}

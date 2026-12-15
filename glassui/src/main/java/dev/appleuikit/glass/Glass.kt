package dev.appleuikit.glass

import android.os.Build
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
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
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.*
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.catalog.components.*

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


@Composable fun GlassCard(theme: GlassTheme, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(theme.card).padding(16.dp), verticalArrangement=Arrangement.spacedBy(12.dp), content=content)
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

// Thin wrappers around the original Backdrop 1.0.1 catalog, not reimplemented animations.
private fun GlassTheme.useOptics() = enabled && Build.VERSION.SDK_INT >= 33

@Composable fun GlassButton(text: String, backdrop: LayerBackdrop, theme: GlassTheme, modifier: Modifier = Modifier, onClick: () -> Unit) {
    if(theme.useOptics()) {
        LiquidButton(onClick=onClick,backdrop=backdrop,modifier=modifier,surfaceColor=theme.tint,
            opticalBlur=theme.blur*.5f,opticalDepth=theme.depth*24f/22f) {
            Text(text,color=theme.text,fontSize=16.sp)
        }
    } else {
        Box(modifier.clip(CircleShape).background(theme.card).border(1.dp,theme.muted.copy(alpha=.18f),CircleShape)
            .clickable(role=Role.Button,onClick=onClick).heightIn(min=48.dp).padding(horizontal=16.dp),contentAlignment=Alignment.Center) {
            Text(text,color=theme.text,fontSize=16.sp)
        }
    }
}

@Composable fun GlassSwitch(checked: Boolean, theme: GlassTheme, backdrop: LayerBackdrop, onChange: (Boolean) -> Unit) {
    val current by rememberUpdatedState(checked)
    val callback by rememberUpdatedState(onChange)
    val selected=remember { { current } }
    val select=remember { { v:Boolean -> callback(v) } }
    if(theme.useOptics()) {
        LiquidToggle(selected=selected,onSelect=select,backdrop=backdrop,modifier=Modifier.heightIn(min=48.dp),
            lightTheme=!theme.dark,opticalBlurScale=theme.blur/4f,opticalDepthScale=(theme.depth/22f).coerceIn(0f,1.3f))
    } else Switch(checked=checked,onCheckedChange=onChange)
}

@Composable fun GlassSlider(value: Float, backdrop: LayerBackdrop, theme: GlassTheme, onChange: (Float) -> Unit) {
    val current by rememberUpdatedState(value)
    val callback by rememberUpdatedState(onChange)
    val get=remember { { current } }
    val change=remember { { v:Float -> callback(v) } }
    if(theme.useOptics()) {
        LiquidSlider(value=get,onValueChange=change,valueRange=0f..1f,visibilityThreshold=.001f,
            backdrop=backdrop,modifier=Modifier.fillMaxWidth().height(54.dp),lightTheme=!theme.dark,
            opticalBlurScale=theme.blur/4f,opticalDepthScale=(theme.depth/22f).coerceIn(0f,1.3f),accentOverride=theme.accent)
    } else Slider(value=value,onValueChange=onChange)
}

@Composable fun GlassDock(labels: List<String>, icons: List<@Composable ()->Unit>, selected: Int, backdrop: LayerBackdrop, theme: GlassTheme, onSelect: (Int)->Unit, modifier: Modifier=Modifier) {
    require(labels.isNotEmpty() && labels.size==icons.size)
    val current by rememberUpdatedState(selected)
    val callback by rememberUpdatedState(onSelect)
    val get=remember { { current } }
    val select=remember { { i:Int -> callback(i) } }
    if(theme.useOptics() && labels.size>1) {
        LiquidBottomTabs(selectedTabIndex=get,onTabSelected=select,backdrop=backdrop,tabsCount=labels.size,
            modifier=modifier.fillMaxWidth(),lightTheme=!theme.dark,accentOverride=theme.accent,
            opticalBlur=theme.blur*2f,opticalDepth=theme.depth*24f/22f) {
            labels.forEachIndexed { i,label ->
                LiquidBottomTab(onClick={select(i)}) {
                    CompositionLocalProvider(LocalContentColor provides if(i==selected)theme.accent else theme.text){icons[i]()}
                    Text(label,fontSize=10.sp,color=if(i==selected)theme.accent else theme.text)
                }
            }
        }
    } else {
        Row(modifier.fillMaxWidth().height(64.dp).clip(CircleShape).background(theme.card),verticalAlignment=Alignment.CenterVertically) {
            labels.forEachIndexed { i,label ->
                Column(Modifier.weight(1f).fillMaxHeight().clickable(role=Role.Tab){onSelect(i)},
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                    CompositionLocalProvider(LocalContentColor provides if(i==selected)theme.accent else theme.text){icons[i]()}
                    Text(label,fontSize=10.sp,color=if(i==selected)theme.accent else theme.text)
                }
            }
        }
    }
}

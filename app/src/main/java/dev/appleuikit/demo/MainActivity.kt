package dev.appleuikit.demo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import dev.appleuikit.glass.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { Catalog { dark -> enableEdgeToEdge(statusBarStyle=if(dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT) else SystemBarStyle.light(android.graphics.Color.TRANSPARENT,android.graphics.Color.TRANSPARENT),navigationBarStyle=if(dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT) else SystemBarStyle.light(android.graphics.Color.TRANSPARENT,android.graphics.Color.TRANSPARENT)) } }
    }
}

@Composable private fun Catalog(systemBars: (Boolean)->Unit) {
    val systemDark=isSystemInDarkTheme()
    var mode by rememberSaveable { mutableIntStateOf(0) }
    val dark=when(mode){1->false;2->true;else->systemDark}
    var glass by rememberSaveable{mutableStateOf(true)}
    var red by rememberSaveable{mutableStateOf(true)}
    var blur by rememberSaveable{mutableFloatStateOf(4f/16f)}
    var depth by rememberSaveable{mutableFloatStateOf(22f/40f)}
    val theme=GlassTheme(dark,if(red)Color(0xFFFF3B30) else Color(0xFF007AFF),glass,blur*16,depth*40)
    SideEffect { systemBars(dark) }
    var tab by rememberSaveable {mutableIntStateOf(0)}
    var query by rememberSaveable {mutableStateOf("")}
    var enabled by rememberSaveable {mutableStateOf(true)}
    var segment by rememberSaveable {mutableIntStateOf(0)}
    var level by rememberSaveable {mutableFloatStateOf(.63f)}
    var dialog by remember {mutableStateOf(false)}
    var menu by remember {mutableStateOf(false)}
    var count by rememberSaveable {mutableIntStateOf(0)}
    var saved by rememberSaveable {mutableStateOf("")}
    // The background and the scroll content must never sample their own recording.
    val cardsBackdrop=rememberLayerBackdrop()
    val backgroundBackdrop=rememberLayerBackdrop()
    val backdrop=rememberLayerBackdrop()
    val labels=listOf("Обзор","Кнопки","Эффекты","Настройки")
    MaterialTheme(colorScheme=if(dark)darkColorScheme(primary=theme.accent,background=theme.background,surface=theme.card,onSurface=theme.text) else lightColorScheme(primary=theme.accent,background=theme.background,surface=theme.card,onSurface=theme.text)) {
        Box(Modifier.fillMaxSize().background(theme.background)) {
            // Separate static background for card optics; controls keep their own unchanged source.
            Box(Modifier.matchParentSize().layerBackdrop(cardsBackdrop).background(theme.background))
            Box(Modifier.matchParentSize().layerBackdrop(backgroundBackdrop).background(theme.card))
            Column(Modifier.fillMaxSize().layerBackdrop(backdrop).background(theme.background).statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal=18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
                Spacer(Modifier.height(6.dp))
                Text("Apple UI Kit",fontSize=34.sp,fontWeight=FontWeight.Bold,color=theme.text)
                Text("Каталог компонентов · 0.1.11",color=theme.muted,fontSize=14.sp)
                Box(Modifier.fillMaxWidth().height(126.dp).background(Brush.linearGradient(listOf(Color(0xFF5367EE),Color(0xFFBB65D9),Color(0xFFEB9657))),RoundedCornerShape(24.dp)).padding(18.dp)) {
                    Column {Text("Liquid Glass",color=Color.White,fontSize=25.sp,fontWeight=FontWeight.SemiBold);Text("Прокручивай фон под стеклом",color=Color.White,fontSize=13.sp)}
                    Box(Modifier.align(Alignment.BottomEnd).size(48.dp).background(Color.White.copy(alpha=.65f),RoundedCornerShape(15.dp)))
                }
                Spacer(Modifier.height(48.dp))
                fun visible(name:String,section:Int):Boolean = (tab==0 || tab==section) && (query.isBlank() || name.contains(query,ignoreCase=true))
                if(visible("Кнопки анимация",1)) GlassCard(theme,backdrop=cardsBackdrop) {
                    Heading("Кнопки",theme)
                    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) { GlassButton("‹",backgroundBackdrop,theme){ count++ }; GlassButton("Готово",backgroundBackdrop,theme,Modifier.weight(1f)){count++}; GlassButton("+",backgroundBackdrop,theme){count++} }
                    GlassButton("Продолжить",backgroundBackdrop,theme,Modifier.fillMaxWidth(),GlassButtonStyle.Primary){count++}
                    GlassButton("Отмена",backgroundBackdrop,theme,Modifier.fillMaxWidth(),GlassButtonStyle.Cancel){count++}
                    Text("Нажатий: $count",color=theme.muted)
                }
                if(visible("Переключатели ползунки",1)) GlassGroup(theme,cardsBackdrop,header={Heading("Управление",theme)},rows=listOf(
                    { Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                        Text("Переключатель",Modifier.weight(1f),color=theme.text)
                        GlassSwitch(enabled,theme,backgroundBackdrop){enabled=it}
                    } },
                    { Column(Modifier.fillMaxWidth()){
                        Text("Ползунок · ${(level*100).toInt()}%",color=theme.text)
                        GlassSlider(level,backgroundBackdrop,theme){level=it}
                    } },
                    { GlassSegments(listOf("День","Неделя","Месяц"),segment,theme,backgroundBackdrop){segment=it} }
                ))
                if(visible("Меню диалог плашки",1)) GlassCard(theme,backdrop=cardsBackdrop) {
                    Heading("Меню и окна",theme)
                    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {GlassButton("Диалог",backgroundBackdrop,theme,Modifier.weight(1f)){dialog=true};GlassButton("Меню",backgroundBackdrop,theme,Modifier.weight(1f)){menu=true}}
                    if(saved.isNotEmpty())Text(saved,color=theme.muted)
                }
                if(visible("Эффекты стекло преломление размытие",2)) GlassGroup(theme,cardsBackdrop,header={Heading("Настройка оптики",theme)},rows=listOf(
                    { Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                        Text("Liquid Glass",Modifier.weight(1f),color=theme.text)
                        GlassSwitch(glass,theme,backgroundBackdrop){glass=it}
                    } },
                    { Column(Modifier.fillMaxWidth()){
                        Text("Размытие: ${(blur*16).toInt()} dp",color=theme.text)
                        GlassSlider(blur,backgroundBackdrop,theme){blur=it}
                    } },
                    { Column(Modifier.fillMaxWidth()){
                        Text("Глубина линзы: ${(depth*40).toInt()} dp",color=theme.text)
                        GlassSlider(depth,backgroundBackdrop,theme){depth=it}
                    } }
                ))
                if(visible("Настройки тема цвета",3)) GlassGroup(theme,cardsBackdrop,header={Heading("Оформление",theme)},rows=listOf(
                    { GlassSegments(listOf("Система","Светлая","Тёмная"),mode,theme,backgroundBackdrop){mode=it} },
                    { Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                        Text("Красный акцент",Modifier.weight(1f),color=theme.text)
                        GlassSwitch(red,theme,backgroundBackdrop){red=it}
                    } },
                    { Text("Без разрешений и доступа к сети",color=theme.muted,fontSize=14.sp) }
                ))
                repeat(4){i->GlassCard(theme,backdrop=cardsBackdrop){Heading("Образец контента ${i+1}",theme);Text("Прокручивай карточки за нижней навигацией, чтобы оценить прозрачность и преломление.",color=theme.muted,fontSize=14.sp)}}
                Spacer(Modifier.height(112.dp))
            }
            GlassSearch(query,{query=it},backdrop,theme,Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top=224.dp,start=18.dp,end=18.dp))
            GlassDock(labels,listOf({Icon(Icons.Default.Home,null,Modifier.size(28.dp))},{Icon(Icons.Default.Favorite,null,Modifier.size(28.dp))},{Icon(Icons.Default.Star,null,Modifier.size(28.dp))},{Icon(Icons.Default.Settings,null,Modifier.size(28.dp))}),tab,backdrop,theme,{tab=it;query=""},Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal=14.dp,vertical=8.dp))
            if(dialog || menu) {
                GlassPopup(backdrop,theme,onDismiss={dialog=false;menu=false}) { popupBackdrop ->
                    val popupTheme=theme.copy(blur=6f,depth=12f)
                    Heading(if(dialog)"Подтверждение" else "Действия",theme)
                    Text(if(dialog)"Проверка стеклянного диалога" else "Выбери действие",color=theme.text)
                    GlassButton(if(dialog)"Подтвердить" else "Сохранить",popupBackdrop,popupTheme,Modifier.fillMaxWidth(),GlassButtonStyle.Primary){saved="Действие выполнено";dialog=false;menu=false}
                    GlassButton("Отмена",popupBackdrop,popupTheme,Modifier.fillMaxWidth(),GlassButtonStyle.Cancel){dialog=false;menu=false}
                }
            }
        }
    }
}
@Composable private fun Heading(text:String,theme:GlassTheme){Text(text,color=theme.text,fontWeight=FontWeight.SemiBold,fontSize=20.sp)}

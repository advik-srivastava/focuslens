package com.crazifiedstudios.focuslens.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.crazifiedstudios.focuslens.App
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object Icons {
    private fun of(vararg paths: String) = ImageVector.Builder("", 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach { addPath(addPathNodes(it), stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) }
    }.build()

    private fun ring(x: Double, y: Double, r: Double) = "M${x - r},${y}a$r,$r 0 1 0 ${2 * r},0a$r,$r 0 1 0 ${-2 * r},0"
    val next = of("M9,5l7,7l-7,7")
    val previous = of("M15,5l-7,7l7,7")
    val back = of("M20,12H5m6,-7l-7,7l7,7")
    val overview = of(ring(12.0, 12.0, 8.5), "M12,7v5l3,2")
    val activity = of("M5,5v14M9,7h10M9,12h6M9,17h9")
    val reports = of("M5,20V11M12,20V4M19,20v-6")
    val settings = of("M4,7h9m5,0h2M4,17h2m5,0h9", ring(15.5, 7.0, 2.5), ring(8.5, 17.0, 2.5))
    val share = of("M12,15V3m-4,4l4,-4l4,4M6,11H5v10h14V11h-1")
    val check = of("M5,12l5,5l9,-10")
    val game = of("M7,8h10a4,4 0 0 1 4,4c0,5 -3,6 -5,3H8c-2,3 -5,2 -5,-3a4,4 0 0 1 4,-4z", "M8,10.5v3M6.5,12h3")
}

/** True when text is set large enough that side-by-side layouts stop fitting. */
val largeText: Boolean @Composable get() = LocalDensity.current.fontScale > 1.2f

@Composable
fun Words(text: String, modifier: Modifier = Modifier, style: TextStyle = Type.small, color: Color = colors.secondary, align: TextAlign? = null) =
    Text(text = text, modifier = modifier, color = color, style = style, textAlign = align)

@Composable
fun Title(text: String, modifier: Modifier = Modifier) = Text(text, modifier.semantics { heading() }, colors.ink, style = Type.title)

@Composable
fun Heading(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(start = 4.dp, end = 4.dp, top = 28.dp, bottom = 10.dp).semantics { heading() }, colors.ink, style = Type.section)

@Composable
fun Note(text: String) = Words(text, Modifier.padding(start = 4.dp, end = 4.dp, top = 10.dp), Type.tiny)

@Composable
fun Bullets(vararg items: String) = Column(Modifier.padding(horizontal = 4.dp)) {
    items.forEach {
        Row(Modifier.padding(vertical = 4.dp)) {
            Words("•", Modifier.width(18.dp), Type.body, colors.ink)
            Words(it, style = Type.body, color = colors.ink)
        }
    }
}

/** A scrolling page. The status bar area stays clear, and wide screens keep a readable width. */
@Composable
fun Page(onBack: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) = Box(Modifier.fillMaxSize().background(colors.bg).statusBarsPadding(), Alignment.TopCenter) {
    Column(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
        if (onBack != null) BackButton(onBack, Modifier.padding(start = 8.dp, top = 4.dp))
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 28.dp), content = content)
    }
}

@Composable
fun SubPage(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Page(onBack) {
    Title(title, Modifier.padding(start = 4.dp, end = 4.dp, bottom = 14.dp))
    content()
}

@Composable
fun BackButton(onBack: () -> Unit, modifier: Modifier = Modifier) = RoundIcon(Icons.back, "Back", modifier, onClick = onBack)

@Composable
fun RoundIcon(icon: ImageVector, label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    Box(modifier.size(48.dp).clip(CircleShape).clickable(enabled, role = Role.Button, onClick = onClick), Alignment.Center) {
        Icon(icon, label, Modifier.size(24.dp), if (enabled) colors.accent else colors.line)
    }

@Composable
fun TabHead(title: String, action: @Composable () -> Unit = {}) =
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 10.dp).heightIn(min = 48.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Title(title, Modifier.weight(1f, false))
        action()
    }

@Composable
fun TextAction(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Box(modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 4.dp), Alignment.Center) {
        Text(text, color = colors.accent, style = Type.small, fontWeight = FontWeight.Medium)
    }

/** A rounded group of rows. Each row draws its own line above, except the first. */
class Rows(private val inset: Dp) {
    private val list = mutableListOf<@Composable () -> Unit>()
    fun add(row: @Composable () -> Unit) { list += row }

    @Composable
    fun Draw(modifier: Modifier) {
        val line = colors.line
        Column(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.surface)) {
            list.forEachIndexed { i, row ->
                Box(if (i == 0) Modifier else Modifier.drawBehind { drawLine(line, Offset(inset.toPx(), 0f), Offset(size.width, 0f), 1.dp.toPx()) }) { row() }
            }
        }
    }
}

@Composable
fun Group(modifier: Modifier = Modifier, inset: Dp = 14.dp, build: Rows.() -> Unit) = Rows(inset).apply(build).Draw(modifier)

/** Takes only the width it needs, up to a share of what is left, so the label keeps its space. */
private fun Modifier.atMost(share: Float) = layout { child, limits ->
    val placed = child.measure(limits.copy(minWidth = 0, maxWidth = (limits.maxWidth * share).toInt()))
    layout(placed.width, placed.height) { placed.placeRelative(0, 0) }
}

fun Rows.row(
    label: String, value: String = "", sub: String = "", tint: ((Tokens) -> Color)? = null, bold: Boolean = false,
    lead: (@Composable () -> Unit)? = null, trail: (@Composable () -> Unit)? = null, onClick: (() -> Unit)? = null,
) = add {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier.semantics(mergeDescendants = true) {})
            .heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        lead?.invoke()
        Column(Modifier.weight(1f)) {
            Text(label, color = tint?.invoke(colors) ?: colors.ink, style = if (bold) Type.bodyMedium else Type.body)
            if (sub.isNotEmpty()) Words(sub, style = Type.tiny)
        }
        if (value.isNotEmpty()) Words(value, Modifier.atMost(0.58f), Type.body, align = TextAlign.End)
        trail?.invoke()
        if (onClick != null && trail == null && tint == null) Chevron()
    }
}

fun Rows.switch(label: String, on: Boolean, sub: String = "", onChange: (Boolean) -> Unit) = add {
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = colors.ink, style = Type.body)
            if (sub.isNotEmpty()) Words(sub, style = Type.tiny)
        }
        Box(Modifier.size(52.dp, 32.dp).clip(CircleShape).background(if (on) colors.good else colors.hatch).padding(3.dp), if (on) Alignment.CenterEnd else Alignment.CenterStart) {
            Box(Modifier.size(26.dp).clip(CircleShape).background(Color.White))
        }
    }
}

fun Rows.choice(label: String, chosen: Boolean, sub: String = "", onClick: () -> Unit) = add {
    Row(
        Modifier.fillMaxWidth().selectable(chosen, role = Role.RadioButton, onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = colors.ink, style = Type.body)
            if (sub.isNotEmpty()) Words(sub, style = Type.tiny)
        }
        if (chosen) Icon(Icons.check, null, Modifier.size(24.dp), colors.accent)
    }
}

@Composable
fun Chevron() = Icon(Icons.next, null, Modifier.size(18.dp), colors.secondary)

@Composable
fun Button(text: String, modifier: Modifier = Modifier, quiet: Boolean = false, danger: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val back = if (quiet) Color.Transparent else if (!enabled) colors.fill else if (danger) colors.bad else colors.accent
    val ink = if (quiet) colors.accent else if (!enabled) colors.secondary else if (danger) colors.onBad else colors.onAccent
    Box(
        modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(15.dp)).background(back)
            .clickable(enabled, role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        Alignment.Center,
    ) { Text(text, color = ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) }
}

@Composable
fun <T> Segments(options: List<Pair<T, String>>, chosen: T, onChoose: (T) -> Unit) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.fill).padding(3.dp).selectableGroup()) {
        options.forEach { (v, label) ->
            val on = v == chosen
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (on) (if (colors.bg == Color.Black) Color(0xFF5A5A5F) else colors.surface) else Color.Transparent)
                    .selectable(on, role = Role.Tab) { onChoose(v) }.heightIn(min = 48.dp).padding(2.dp),
                Alignment.Center,
            ) { Text(label, color = if (on) colors.ink else colors.secondary, autoSize = TextAutoSize.StepBased(10.sp, 15.sp), fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 1, softWrap = false) }
        }
    }

@Composable
fun DateBar(label: String, canGoBack: Boolean, canGoOn: Boolean, onBack: () -> Unit, onOn: () -> Unit, onPick: (() -> Unit)? = null) =
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        RoundIcon(Icons.previous, "Earlier", enabled = canGoBack, onClick = onBack)
        Box(
            Modifier.weight(1f, false).clip(RoundedCornerShape(10.dp)).then(if (onPick != null) Modifier.clickable(onClickLabel = "Choose a date", role = Role.Button, onClick = onPick) else Modifier)
                .heightIn(min = 48.dp).padding(horizontal = 8.dp),
            Alignment.Center,
        ) { Text(label, color = colors.ink, style = Type.bodyMedium, textAlign = TextAlign.Center) }
        RoundIcon(Icons.next, "Later", enabled = canGoOn, onClick = onOn)
    }

/** Pairs of a label and a number, two to a row. */
@Composable
fun Facts(items: List<Pair<String, String>>) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.surface).padding(16.dp), Arrangement.spacedBy(16.dp),
) {
    items.chunked(if (largeText) 1 else 2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            pair.forEach { (label, value) ->
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                    Text(value, color = colors.ink, fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
                    Words(label, style = Type.tiny)
                }
            }
            if (pair.size == 1 && !largeText) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
fun Nothing(title: String, text: String) = Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 60.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
    Text(title, color = colors.ink, style = Type.body, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    Words(text, align = TextAlign.Center)
}

@Composable
fun Banner(title: String, text: String, action: String, onClick: () -> Unit) =
    Column(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.surface).padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 4.dp)) {
        Text(title, color = colors.ink, style = Type.body, fontWeight = FontWeight.SemiBold)
        Words(text, Modifier.padding(top = 4.dp))
        TextAction(action, onClick = onClick)
    }

@Composable
fun Dot(color: Color, size: Dp = 10.dp) = Box(Modifier.size(size).clip(CircleShape).background(color))

/** The app's own icon, read from this phone. A removed app shows its first letter instead. */
@Composable
fun AppIcon(pkg: String, label: String, size: Dp = 40.dp) {
    val app = LocalContext.current.applicationContext as? App
    val px = with(LocalDensity.current) { size.roundToPx() }
    val image by produceState(cache[pkg], pkg) {
        if (value == null && app != null) value = withContext(Dispatchers.IO) { app.apps.icon(pkg)?.toBitmap(px, px)?.asImageBitmap()?.also { cache[pkg] = it } }
    }
    val shape = RoundedCornerShape(size * 0.27f)
    val i = image
    if (i != null) Image(i, null, Modifier.size(size).clip(shape))
    else Box(Modifier.size(size).clip(shape).background(colors.fill), Alignment.Center) {
        Text(label.take(1).uppercase(), color = colors.secondary, fontSize = with(LocalDensity.current) { (size * 0.45f).toSp() }, fontWeight = FontWeight.SemiBold)
    }
}

private val cache = java.util.concurrent.ConcurrentHashMap<String, ImageBitmap>()

@Composable
fun GameIcon(size: Dp = 40.dp) = Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.27f)).background(Color(0xFF7954C9)), Alignment.Center) {
    Icon(Icons.game, null, Modifier.size(size * 0.65f), Color.White)
}

fun DrawScope.hatch(color: Color, topLeft: Offset, size: Size) = clipRect(topLeft.x, topLeft.y, topLeft.x + size.width, topLeft.y + size.height) {
    val step = 6.dp.toPx()
    var x = topLeft.x - size.height
    while (x < topLeft.x + size.width) {
        drawLine(color, Offset(x, topLeft.y + size.height), Offset(x + size.height, topLeft.y), 1.8.dp.toPx())
        x += step
    }
}

/** [hatched] entries mean missing or unclassified time. */
data class Key(val label: String, val color: Color, val hatched: Boolean = false)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Legend(keys: List<Key>) = FlowRow(Modifier.padding(top = 8.dp), Arrangement.spacedBy(14.dp), Arrangement.spacedBy(4.dp)) {
    keys.forEach { k ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Canvas(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp))) { if (k.hatched) hatch(k.color, Offset.Zero, size) else drawRect(k.color) }
            Words(k.label, style = Type.tiny)
        }
    }
}

package com.crazifiedstudios.focuslens.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crazifiedstudios.focuslens.system.Pin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun PinPad(title: String, text: String, error: String, enabled: Boolean = true, onCancel: (() -> Unit)?, footer: @Composable () -> Unit = {}, onPin: (String) -> Unit) {
    var digits by remember(title) { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().background(colors.bg).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        Text(title, Modifier.semantics { heading() }, colors.ink, fontSize = 26.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Words(error.ifEmpty { text }, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = if (error.isEmpty()) colors.secondary else colors.bad, align = TextAlign.Center)
        Row(Modifier.padding(vertical = 18.dp).semantics { contentDescription = "${digits.length} of 4 digits entered" }, Arrangement.spacedBy(20.dp)) {
            repeat(4) { Box(Modifier.size(14.dp).clip(CircleShape).background(if (it < digits.length) colors.ink else colors.bg).border(1.5.dp, colors.secondary, CircleShape)) }
        }
        fun press(n: String) {
            if (!enabled || digits.length >= 4) return
            digits += n
            if (digits.length == 4) { onPin(digits); digits = "" }
        }
        listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("Cancel", "0", "Delete")).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                line.forEach { k ->
                    val digit = k.length == 1
                    if (k == "Cancel" && onCancel == null) return@forEach Spacer(Modifier.size(68.dp))
                    Box(
                        Modifier.size(68.dp).clip(CircleShape).background(if (digit) colors.surface else colors.bg)
                            .clickable(role = Role.Button) { if (digit) press(k) else if (k == "Delete") digits = digits.dropLast(1) else onCancel?.invoke() },
                        Alignment.Center,
                    ) { Text(k, color = colors.ink, autoSize = TextAutoSize.StepBased(10.sp, if (digit) 27.sp else 14.sp), fontWeight = if (digit) null else FontWeight.Medium, maxLines = 1, softWrap = false) }
                }
            }
        }
        footer()
    }
}

/** Creates a PIN by asking for it twice. */
@Composable
fun NewPin(m: Model, onCancel: (() -> Unit)?, onDone: () -> Unit) {
    var first by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    if (first.isEmpty()) PinPad("Create a parent PIN", "Only parents should know it.", error, onCancel = onCancel) { first = it; error = "" }
    else PinPad("Enter it again", "To make sure it’s right.", "", onCancel = onCancel) {
        if (it != first) { first = ""; error = "The PINs didn’t match. Try again." } else scope.launch { m.app.pin.set(it); onDone() }
    }
}

/** Covers the app until the PIN is right. Also handles a forgotten PIN and choosing a new one. */
@Composable
fun PinGate(m: Model) {
    val action = m.pending
    if (action == null && !m.changingPin) return
    val close = { m.pending = null; m.changingPin = false }
    BackHandler(onBack = close)
    // Touches must not reach the page underneath.
    Box(Modifier.fillMaxSize().background(colors.bg).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }) {
        if (m.changingPin) {
            NewPin(m, close) { close(); m.message.value = "PIN changed" }
            return@Box
        }
        var forgot by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf("") }
        var wait by remember { mutableLongStateOf(0) }
        val scope = rememberCoroutineScope()
        LaunchedEffect(Unit) { wait = m.app.pin.waiting() }
        LaunchedEffect(wait > 0) { while (wait > 0) { delay(1000); wait = m.app.pin.waiting() } }
        fun answer(result: Pin.Result, wrong: String, right: () -> Unit) = when (result) {
            Pin.Result.Right -> right()
            Pin.Result.Wrong -> error = wrong
            is Pin.Result.Wait -> { error = ""; wait = result.ms }
        }
        val locked = if (wait > 0) "Too many tries. Wait ${wait / 60_000}:${(wait / 1000 % 60).toString().padStart(2, '0')}." else error
        if (!forgot) PinPad("Parent PIN", "Enter the PIN to continue.", locked, wait == 0L, close, { TextAction("Forgot PIN?") { forgot = true; error = "" } }) {
            scope.launch { answer(m.app.pin.check(it), "Wrong PIN") { m.unlocked = true; m.pending = null; action?.invoke() } }
        } else Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp), Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
        ) {
            var code by remember { mutableStateOf("") }
            Text("Forgot PIN", Modifier.semantics { heading() }, colors.ink, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
            Words(locked.ifEmpty { "Enter the recovery code from setup." }, color = if (locked.isEmpty()) colors.secondary else colors.bad, align = TextAlign.Center)
            OutlinedTextField(
                code, { v -> code = v.filter { it.isDigit() || it == '-' }.take(9) }, Modifier.fillMaxWidth().padding(top = 8.dp), singleLine = true, shape = RoundedCornerShape(12.dp),
                label = { Text("Recovery code") }, placeholder = { Text("0000-0000") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Button("Continue", enabled = wait == 0L && code.count(Char::isDigit) == 8) {
                scope.launch { answer(m.app.pin.checkCode(code), "That code isn’t right. Check what you wrote down.") { m.changingPin = true; m.pending = null } }
            }
            Button("Cancel", quiet = true, onClick = close)
        }
    }
}

@file:OptIn(ExperimentalMaterial3Api::class)

package com.kotokaplya.app

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.sin

// ---------- Цвета ----------
val Ink = Color(0xFF1E3550)
val Muted = Color(0xFF7D8FA8)
val SkyTop = Color(0xFFCFEAFF)
val SkyMid = Color(0xFFE9F6FF)
val Blue = Color(0xFF3FA2F2)
val Coral = Color(0xFFFF7A88)
val CardBg = Color.White

@Composable
fun KotoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Blue,
            onPrimary = Color.White,
            secondary = Blue,
            background = SkyMid,
            surface = Color.White,
            onSurface = Ink,
            onBackground = Ink,
        ),
        content = content,
    )
}

class MainActivity : ComponentActivity() {
    private var reminders by mutableStateOf(listOf<Reminder>())

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        reminders = Store.all(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Scheduler.ensureChannel(this)
        reminders = Store.all(this)
        Scheduler.scheduleAll(this)
        setContent {
            KotoTheme {
                HomeScreen(
                    reminders = reminders,
                    onSave = { r ->
                        Store.save(this, r)
                        Scheduler.schedule(this, r)
                        if (r.lastDone > System.currentTimeMillis() - 5_000L) Scheduler.cancelNotification(this, r.kind)
                        reminders = Store.all(this)
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        reminders = Store.all(this)
        Store.prefs(this).registerOnSharedPreferenceChangeListener(prefsListener)
    }

    override fun onPause() {
        super.onPause()
        Store.prefs(this).unregisterOnSharedPreferenceChangeListener(prefsListener)
    }
}

// ---------- Главный экран ----------

@Composable
fun HomeScreen(reminders: List<Reminder>, onSave: (Reminder) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(15_000L)
        }
    }
    LaunchedEffect(reminders) { now = System.currentTimeMillis() }

    var editing by remember { mutableStateOf<Kind?>(null) }
    var tapCount by remember { mutableIntStateOf(0) }
    var cheerKey by remember { mutableIntStateOf(0) }
    var cheering by remember { mutableStateOf(false) }
    var thanks by remember { mutableStateOf(false) }
    LaunchedEffect(cheerKey) {
        if (cheerKey > 0) {
            cheering = true
            delay(2600L)
            cheering = false
            thanks = false
        }
    }

    // разрешения
    var permTick by remember { mutableIntStateOf(0) }
    val notifOk = remember(now, permTick) { Scheduler.canNotify(ctx) }
    val batteryOk = remember(now, permTick) { isIgnoringBattery(ctx) }
    var tipsDismissed by remember { mutableStateOf(Store.tipsDismissed(ctx)) }
    var askedOnce by remember { mutableStateOf(false) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permTick++
        if (it) Scheduler.scheduleAll(ctx)
    }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && !Scheduler.canNotify(ctx)) {
            askedOnce = true
            permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // настроение котика
    val overdue = reminders.filter { it.isOverdue(now) }
    val soon = reminders.filter { it.enabled && !it.isOverdue(now) }.minByOrNull { it.dueAt() }
    val soonish = soon != null && soon.dueAt() - now < 12L * 3_600_000L
    val mood = when {
        cheering -> Mood.HAPPY
        overdue.isNotEmpty() -> Mood.SAD
        else -> Mood.NORMAL
    }
    val happyPhrases = listOf(
        "Всё свежее, мур! 💙",
        "Водичка чистая — я счастлив!",
        "Ты лучший хозяин на свете ✨",
        "Буль-буль! Пью с удовольствием",
        "Мр-р-р… можно погладить?",
    )
    val bubble = when {
        thanks -> "Мур-р! Спасибо, свежо и вкусно! 💙"
        overdue.isNotEmpty() -> overdue.first().kind.bubbleOverdue +
            if (overdue.size > 1) " (и ещё ${overdue.size - 1})" else ""
        soonish && soon != null -> "Скоро: ${soon.kind.title.lowercase()} — ${Fmt.remaining(soon.dueAt(), now)}"
        else -> happyPhrases[tapCount % happyPhrases.size]
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(SkyTop, SkyMid, Color.White)))
    ) {
        BackgroundBubbles()

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column(Modifier.padding(top = 6.dp, start = 4.dp)) {
                    Text("Котокапля", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
                    Text(Fmt.todayTitle(now), fontSize = 14.sp, color = Muted)
                }
            }

            item {
                MascotSection(
                    mood = mood,
                    bubble = bubble,
                    onTap = {
                        tapCount++
                        if (overdue.isEmpty()) cheerKey++
                    },
                )
            }

            if (!notifOk) {
                item {
                    InfoCard(
                        emoji = "🔔",
                        title = "Включите уведомления",
                        text = "Без них котик не сможет напомнить о воде и фильтрах.",
                        button = "Разрешить",
                        accent = Coral,
                        onClick = {
                            if (Build.VERSION.SDK_INT >= 33 && !askedOnce) {
                                askedOnce = true
                                permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                openNotificationSettings(ctx)
                            }
                        },
                    )
                }
            }

            if (!tipsDismissed) {
                item {
                    XiaomiTipsCard(
                        batteryOk = batteryOk,
                        onAutostart = { openAutostart(ctx) },
                        onBattery = { openBatterySettings(ctx); permTick++ },
                        onDismiss = {
                            tipsDismissed = true
                            Store.setTipsDismissed(ctx, true)
                        },
                    )
                }
            }

            item {
                Text(
                    "Напоминания",
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Muted,
                )
            }

            reminders.forEach { r ->
                item(key = r.kind.key) {
                    ReminderCard(
                        r = r,
                        now = now,
                        onClick = { editing = r.kind },
                        onDone = {
                            val prev = r
                            onSave(r.copy(lastDone = System.currentTimeMillis(), snoozeUntil = 0L))
                            thanks = true
                            cheerKey++
                            scope.launch {
                                snackbar.currentSnackbarData?.dismiss()
                                val res = snackbar.showSnackbar(
                                    message = "${r.kind.emoji} ${r.kind.title}: отмечено",
                                    actionLabel = "Отменить",
                                )
                                if (res == SnackbarResult.ActionPerformed) onSave(prev)
                            }
                        },
                    )
                }
            }

            item {
                Text(
                    "Нажмите на карточку, чтобы настроить таймер",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, bottom = 24.dp),
                    textAlign = TextAlign.Center,
                    fontSize = 13.sp,
                    color = Muted,
                )
            }
        }

        SnackbarHost(
            snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(12.dp),
        )
    }

    val kindToEdit = editing
    if (kindToEdit != null) {
        val r = reminders.first { it.kind == kindToEdit }
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { editing = null },
            sheetState = sheetState,
            containerColor = Color.White,
        ) {
            EditSheet(
                initial = r,
                onSave = {
                    onSave(it)
                    scope.launch {
                        sheetState.hide()
                        editing = null
                    }
                },
                onTest = { draft ->
                    if (!Scheduler.canNotify(ctx)) {
                        openNotificationSettings(ctx)
                    } else {
                        Scheduler.showNotification(ctx, draft)
                    }
                },
            )
        }
    }
}

@Composable
fun BackgroundBubbles() {
    val t = rememberInfiniteTransition(label = "bg")
    val drift by t.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Reverse),
        label = "drift",
    )
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawCircle(Color.White.copy(alpha = 0.55f), radius = w * 0.20f, center = Offset(w * 0.95f, h * 0.06f + drift * 14f))
        drawCircle(Color(0x223FA2F2), radius = w * 0.09f, center = Offset(w * 0.05f, h * 0.20f - drift * 10f))
        drawCircle(Color(0x183FA2F2), radius = w * 0.045f, center = Offset(w * 0.88f, h * 0.33f + drift * 8f))
        drawCircle(Color(0x123FA2F2), radius = w * 0.25f, center = Offset(w * 0.02f, h * 0.92f))
        drawCircle(Color(0x0F3FA2F2), radius = w * 0.16f, center = Offset(w * 1.0f, h * 0.70f - drift * 12f))
    }
}

@Composable
fun MascotSection(mood: Mood, bubble: String, onTap: () -> Unit) {
    val scope = rememberCoroutineScope()
    val jump = remember { Animatable(0f) }
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color.White,
            shadowElevation = 4.dp,
            modifier = Modifier.padding(horizontal = 16.dp),
        ) {
            AnimatedContent(
                targetState = bubble,
                transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(200)) },
                label = "bubble",
            ) { text ->
                Text(
                    text,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 13.dp),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Canvas(
            Modifier
                .offset(y = (-1).dp)
                .size(width = 24.dp, height = 12.dp)
        ) {
            val p = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width / 2f, size.height)
                close()
            }
            drawPath(p, Color.White)
        }
        CatDrop(
            mood = mood,
            modifier = Modifier
                .size(190.dp)
                .graphicsLayer {
                    val j = sin(jump.value * PI).toFloat()
                    translationY = -j * 26.dp.toPx()
                    scaleX = 1f + j * 0.05f
                    scaleY = 1f - j * 0.03f
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    onTap()
                    scope.launch {
                        jump.snapTo(0f)
                        jump.animateTo(1f, tween(520))
                    }
                },
        )
    }
}

@Composable
fun ReminderCard(r: Reminder, now: Long, onClick: () -> Unit, onDone: () -> Unit) {
    val accent = Color(r.kind.accent)
    val overdue = r.isOverdue(now)
    val mainColor = if (overdue) Coral else accent
    val progress by animateFloatAsState(if (r.enabled) r.progress(now) else 0f, tween(600), label = "progress")

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(26.dp),
        color = CardBg,
        shadowElevation = 5.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(r.kind.emoji, fontSize = 26.sp)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.kind.title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text(
                        if (r.enabled) Fmt.schedule(r) else "Напоминание выключено",
                        fontSize = 13.sp,
                        color = Muted,
                    )
                }
                if (r.enabled) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(mainColor.copy(alpha = 0.14f))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            Fmt.remaining(r.dueAt(), now),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (overdue) Coral else Ink,
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            WaterBar(progress = progress, color = mainColor)
            Spacer(Modifier.height(12.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Менял: ${Fmt.dateTime(r.lastDone, now)}",
                    modifier = Modifier.weight(1f),
                    fontSize = 12.sp,
                    color = Muted,
                )
                Button(
                    onClick = onDone,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = mainColor),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Поменял", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** Полоска «сколько прошло до следующей замены». */
@Composable
fun WaterBar(progress: Float, color: Color) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(12.dp)
            .clip(RoundedCornerShape(50))
            .background(Color(0xFFEAF1F8))
    ) {
        if (progress > 0.001f) {
            Box(
                Modifier
                    .fillMaxWidth(progress.coerceIn(0.04f, 1f))
                    .height(12.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.55f), color)))
            )
        }
    }
}

@Composable
fun InfoCard(emoji: String, title: String, text: String, button: String, accent: Color, onClick: () -> Unit) {
    Surface(shape = RoundedCornerShape(22.dp), color = Color.White, shadowElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, fontSize = 28.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, color = Ink, fontSize = 15.sp)
                Text(text, color = Muted, fontSize = 13.sp)
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = onClick,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            ) { Text(button, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
fun XiaomiTipsCard(batteryOk: Boolean, onAutostart: () -> Unit, onBattery: () -> Unit, onDismiss: () -> Unit) {
    Surface(shape = RoundedCornerShape(22.dp), color = Color.White, shadowElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🛡️", fontSize = 24.sp)
                Spacer(Modifier.width(10.dp))
                Text(
                    "Чтобы Xiaomi не «усыплял» напоминания",
                    fontWeight = FontWeight.Bold,
                    color = Ink,
                    fontSize = 15.sp,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Один раз включите автозапуск и снимите ограничения батареи для Котокапли — тогда уведомления придут вовремя.",
                color = Muted,
                fontSize = 13.sp,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onAutostart, shape = RoundedCornerShape(50), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                    Text("Автозапуск", color = Blue)
                }
                OutlinedButton(onClick = onBattery, shape = RoundedCornerShape(50), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                    Text(if (batteryOk) "Батарея ✓" else "Батарея", color = Blue)
                }
            }
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                Text("Готово, скрыть", color = Muted)
            }
        }
    }
}

// ---------- Настройка напоминания ----------

@Composable
fun EditSheet(initial: Reminder, onSave: (Reminder) -> Unit, onTest: (Reminder) -> Unit) {
    val ctx = LocalContext.current
    val accent = Color(initial.kind.accent)

    var enabled by remember { mutableStateOf(initial.enabled) }
    var value by remember { mutableIntStateOf(initial.value) }
    var period by remember { mutableStateOf(initial.period) }
    var hour by remember { mutableIntStateOf(initial.hour) }
    var minute by remember { mutableIntStateOf(initial.minute) }
    var lastDone by remember { mutableLongStateOf(initial.lastDone) }

    val now = System.currentTimeMillis()
    val draft = initial.copy(
        enabled = enabled,
        value = value,
        period = period,
        hour = hour,
        minute = minute,
        lastDone = lastDone,
        snoozeUntil = if (lastDone != initial.lastDone) 0L else initial.snoozeUntil,
    )

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp)
            .padding(bottom = 28.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) { Text(initial.kind.emoji, fontSize = 24.sp) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(initial.kind.title, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
                Text(if (enabled) "Напоминание включено" else "Напоминание выключено", fontSize = 13.sp, color = Muted)
            }
            Switch(
                checked = enabled,
                onCheckedChange = { enabled = it },
                colors = SwitchDefaults.colors(checkedTrackColor = accent),
            )
        }

        SectionLabel("Как часто менять")
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundStepButton("−", accent) { value = (value - 1).coerceAtLeast(1) }
            Text(
                "$value",
                modifier = Modifier.width(64.dp),
                textAlign = TextAlign.Center,
                fontSize = 34.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Ink,
            )
            RoundStepButton("+", accent) { value = (value + 1).coerceAtMost(99) }
            Spacer(Modifier.width(14.dp))
            Text(Fmt.unitNom(value, period), fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Ink)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Period.entries.forEach { p ->
                FilterChip(
                    selected = period == p,
                    onClick = { period = p },
                    label = { Text(p.label) },
                    shape = RoundedCornerShape(50),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accent.copy(alpha = 0.18f),
                        selectedLabelColor = Ink,
                    ),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text("Быстрый выбор:", fontSize = 13.sp, color = Muted)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            initial.kind.presets.forEach { (v, p) ->
                FilterChip(
                    selected = value == v && period == p,
                    onClick = { value = v; period = p },
                    label = { Text(Fmt.every(v, p)) },
                    shape = RoundedCornerShape(50),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accent.copy(alpha = 0.18f),
                        selectedLabelColor = Ink,
                    ),
                )
            }
        }

        if (period != Period.HOURS) {
            SectionLabel("Во сколько напоминать")
            OutlinedButton(
                onClick = {
                    TimePickerDialog(ctx, { _, h, m -> hour = h; minute = m }, hour, minute, true).show()
                },
                shape = RoundedCornerShape(16.dp),
            ) {
                Text("⏰  ${Fmt.time(hour, minute)}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
            }
        }

        SectionLabel("Последняя замена")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                Fmt.dateTime(lastDone, now).replaceFirstChar { it.uppercase() },
                modifier = Modifier.weight(1f),
                fontSize = 16.sp,
                color = Ink,
            )
            TextButton(onClick = { pickDateTime(ctx, lastDone) { lastDone = it } }) {
                Text("Изменить", color = accent, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = { lastDone = System.currentTimeMillis() }) {
                Text("Сейчас", color = accent, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(Modifier.height(12.dp))
        Surface(shape = RoundedCornerShape(18.dp), color = accent.copy(alpha = 0.10f), modifier = Modifier.fillMaxWidth()) {
            val next = draft.nextAlarm(now)
            Text(
                if (next == null) "Напоминание выключено — котик промолчит 🤫"
                else "Следующее напоминание: ${Fmt.dateTime(next, now)}",
                modifier = Modifier.padding(14.dp),
                fontSize = 14.sp,
                color = Ink,
                fontWeight = FontWeight.SemiBold,
            )
        }

        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = { onTest(draft) },
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Icon(Icons.Filled.Notifications, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Проверить", color = accent)
            }
            Button(
                onClick = { onSave(draft) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                contentPadding = PaddingValues(vertical = 12.dp),
            ) {
                Text("Сохранить", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text,
        modifier = Modifier.padding(top = 20.dp, bottom = 8.dp),
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        color = Muted,
    )
}

@Composable
fun RoundStepButton(label: String, color: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.14f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = color)
    }
}

// ---------- Системные помощники ----------

fun pickDateTime(ctx: Context, initial: Long, onPicked: (Long) -> Unit) {
    val c = Calendar.getInstance()
    c.timeInMillis = initial
    val dialog = DatePickerDialog(
        ctx,
        { _, y, m, d ->
            c.set(Calendar.YEAR, y)
            c.set(Calendar.MONTH, m)
            c.set(Calendar.DAY_OF_MONTH, d)
            TimePickerDialog(
                ctx,
                { _, h, min ->
                    c.set(Calendar.HOUR_OF_DAY, h)
                    c.set(Calendar.MINUTE, min)
                    c.set(Calendar.SECOND, 0)
                    onPicked(minOf(c.timeInMillis, System.currentTimeMillis()))
                },
                c.get(Calendar.HOUR_OF_DAY),
                c.get(Calendar.MINUTE),
                true,
            ).show()
        },
        c.get(Calendar.YEAR),
        c.get(Calendar.MONTH),
        c.get(Calendar.DAY_OF_MONTH),
    )
    dialog.datePicker.maxDate = System.currentTimeMillis()
    dialog.show()
}

fun isIgnoringBattery(ctx: Context): Boolean {
    val pm = ctx.getSystemService(PowerManager::class.java) ?: return true
    return pm.isIgnoringBatteryOptimizations(ctx.packageName)
}

private fun tryStart(ctx: Context, intents: List<Intent>) {
    for (i in intents) {
        try {
            ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: Exception) {
        }
    }
}

fun openNotificationSettings(ctx: Context) {
    tryStart(
        ctx,
        listOf(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")),
        ),
    )
}

fun openAutostart(ctx: Context) {
    tryStart(
        ctx,
        listOf(
            Intent().setComponent(
                ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
            ),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")),
        ),
    )
}

@android.annotation.SuppressLint("BatteryLife")
fun openBatterySettings(ctx: Context) {
    tryStart(
        ctx,
        listOf(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")),
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")),
        ),
    )
}

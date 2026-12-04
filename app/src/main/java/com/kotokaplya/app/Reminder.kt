package com.kotokaplya.app

import android.content.Context
import android.content.SharedPreferences
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class Period(val label: String) {
    HOURS("Часы"),
    DAYS("Дни"),
    WEEKS("Недели"),
}

enum class Kind(
    val key: String,
    val title: String,
    val emoji: String,
    val notifTitle: String,
    val bubbleOverdue: String,
    val defaultValue: Int,
    val defaultPeriod: Period,
    val accent: Long,
    val presets: List<Pair<Int, Period>>,
) {
    WATER(
        "water", "Вода", "💧",
        "Пора поменять водичку котику 💧",
        "Мяу! Пора сменить водичку 💧",
        2, Period.DAYS, 0xFF3FA2F2,
        listOf(1 to Period.DAYS, 2 to Period.DAYS, 3 to Period.DAYS),
    ),
    BIG_FILTER(
        "big_filter", "Большой фильтр", "🧽",
        "Пора заменить большой фильтр 🧽",
        "Мур… большой фильтр просит замены",
        4, Period.WEEKS, 0xFF7B83F2,
        listOf(2 to Period.WEEKS, 4 to Period.WEEKS, 6 to Period.WEEKS),
    ),
    SMALL_FILTER(
        "small_filter", "Маленький фильтр", "🫧",
        "Пора заменить маленький фильтр 🫧",
        "Мур… пора поменять маленький фильтр",
        2, Period.WEEKS, 0xFF2EC4A9,
        listOf(1 to Period.WEEKS, 2 to Period.WEEKS, 3 to Period.WEEKS),
    );

    companion object {
        fun of(key: String?): Kind? = entries.firstOrNull { it.key == key }
    }
}

data class Reminder(
    val kind: Kind,
    val enabled: Boolean,
    val value: Int,
    val period: Period,
    val hour: Int,
    val minute: Int,
    val lastDone: Long,
    val snoozeUntil: Long,
) {
    /** Когда наступает срок замены. Для дней/недель — в выбранное время суток. */
    fun dueAt(): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = lastDone
        when (period) {
            Period.HOURS -> c.add(Calendar.HOUR_OF_DAY, value)
            Period.DAYS -> c.add(Calendar.DAY_OF_YEAR, value)
            Period.WEEKS -> c.add(Calendar.DAY_OF_YEAR, value * 7)
        }
        if (period != Period.HOURS) {
            c.set(Calendar.HOUR_OF_DAY, hour)
            c.set(Calendar.MINUTE, minute)
            c.set(Calendar.SECOND, 0)
            c.set(Calendar.MILLISECOND, 0)
        }
        return c.timeInMillis
    }

    fun isOverdue(now: Long): Boolean = enabled && now >= dueAt()

    fun progress(now: Long): Float {
        val due = dueAt()
        val total = (due - lastDone).coerceAtLeast(1L)
        return ((now - lastDone).toFloat() / total.toFloat()).coerceIn(0f, 1f)
    }

    /**
     * Время следующего уведомления.
     * Если срок прошёл, а замену не отметили — повторяем каждый день
     * в выбранное время (для режима «часы» — каждый час).
     */
    fun nextAlarm(now: Long): Long? {
        if (!enabled) return null
        if (snoozeUntil > now) return snoozeUntil
        val due = dueAt()
        if (due > now) return due
        if (period == Period.HOURS) return now + 60L * 60_000L
        val c = Calendar.getInstance()
        c.timeInMillis = now
        c.set(Calendar.HOUR_OF_DAY, hour)
        c.set(Calendar.MINUTE, minute)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        if (c.timeInMillis <= now + 60_000L) c.add(Calendar.DAY_OF_YEAR, 1)
        return c.timeInMillis
    }
}

object Store {
    fun prefs(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences("kotokaplya", Context.MODE_PRIVATE)

    fun load(ctx: Context, kind: Kind): Reminder {
        val p = prefs(ctx)
        val k = kind.key
        var last = p.getLong("${k}_last", 0L)
        if (last == 0L) {
            last = System.currentTimeMillis()
            p.edit().putLong("${k}_last", last).apply()
        }
        val period = Period.entries.getOrNull(p.getInt("${k}_period", kind.defaultPeriod.ordinal))
            ?: kind.defaultPeriod
        return Reminder(
            kind = kind,
            enabled = p.getBoolean("${k}_on", true),
            value = p.getInt("${k}_value", kind.defaultValue),
            period = period,
            hour = p.getInt("${k}_hour", 10),
            minute = p.getInt("${k}_min", 0),
            lastDone = last,
            snoozeUntil = p.getLong("${k}_snooze", 0L),
        )
    }

    fun save(ctx: Context, r: Reminder) {
        val k = r.kind.key
        prefs(ctx).edit()
            .putBoolean("${k}_on", r.enabled)
            .putInt("${k}_value", r.value)
            .putInt("${k}_period", r.period.ordinal)
            .putInt("${k}_hour", r.hour)
            .putInt("${k}_min", r.minute)
            .putLong("${k}_last", r.lastDone)
            .putLong("${k}_snooze", r.snoozeUntil)
            .apply()
    }

    fun all(ctx: Context): List<Reminder> = Kind.entries.map { load(ctx, it) }

    fun tipsDismissed(ctx: Context): Boolean = prefs(ctx).getBoolean("tips_dismissed", false)

    fun setTipsDismissed(ctx: Context, value: Boolean) {
        prefs(ctx).edit().putBoolean("tips_dismissed", value).apply()
    }
}

object Fmt {
    private val ru = Locale("ru")
    private const val MIN = 60_000L
    private const val HOUR = 60 * MIN
    private const val DAY = 24 * HOUR

    fun plural(n: Int, one: String, few: String, many: String): String {
        val n10 = n % 10
        val n100 = n % 100
        return when {
            n10 == 1 && n100 != 11 -> one
            n10 in 2..4 && n100 !in 12..14 -> few
            else -> many
        }
    }

    /** «неделю / недели / недель» — для фразы «каждые …» */
    fun unitAcc(v: Int, p: Period): String = when (p) {
        Period.HOURS -> plural(v, "час", "часа", "часов")
        Period.DAYS -> plural(v, "день", "дня", "дней")
        Period.WEEKS -> plural(v, "неделю", "недели", "недель")
    }

    /** «неделя / недели / недель» — для счётчика */
    fun unitNom(v: Int, p: Period): String = when (p) {
        Period.HOURS -> plural(v, "час", "часа", "часов")
        Period.DAYS -> plural(v, "день", "дня", "дней")
        Period.WEEKS -> plural(v, "неделя", "недели", "недель")
    }

    fun every(value: Int, period: Period): String =
        if (value == 1) {
            when (period) {
                Period.HOURS -> "каждый час"
                Period.DAYS -> "каждый день"
                Period.WEEKS -> "каждую неделю"
            }
        } else {
            "каждые $value ${unitAcc(value, period)}"
        }

    fun time(h: Int, m: Int): String = String.format(Locale.US, "%02d:%02d", h, m)

    fun schedule(r: Reminder): String =
        every(r.value, r.period) + if (r.period != Period.HOURS) " · в ${time(r.hour, r.minute)}" else ""

    fun remaining(due: Long, now: Long): String {
        val diff = due - now
        if (diff <= 0) {
            val overDays = ((-diff) / DAY).toInt()
            return if (overDays >= 1) "Пора! +$overDays д" else "Пора!"
        }
        val days = (diff / DAY).toInt()
        val hours = ((diff % DAY) / HOUR).toInt()
        val mins = ((diff % HOUR) / MIN).toInt()
        return when {
            days > 0 -> "через $days ${plural(days, "день", "дня", "дней")}" +
                (if (hours > 0) " $hours ч" else "")
            hours > 0 -> "через $hours ч" + (if (mins > 0) " $mins мин" else "")
            else -> "через ${mins.coerceAtLeast(1)} мин"
        }
    }

    private fun dayIndex(t: Long): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = t
        return c.get(Calendar.YEAR) * 1000L + c.get(Calendar.DAY_OF_YEAR)
    }

    fun dateTime(t: Long, now: Long): String {
        val hm = SimpleDateFormat("HH:mm", ru).format(Date(t))
        val c = Calendar.getInstance()
        c.timeInMillis = now
        val today = dayIndex(now)
        c.add(Calendar.DAY_OF_YEAR, -1)
        val yesterday = dayIndex(c.timeInMillis)
        c.add(Calendar.DAY_OF_YEAR, 2)
        val tomorrow = dayIndex(c.timeInMillis)
        return when (dayIndex(t)) {
            today -> "сегодня в $hm"
            yesterday -> "вчера в $hm"
            tomorrow -> "завтра в $hm"
            else -> SimpleDateFormat("d MMMM в HH:mm", ru).format(Date(t))
        }
    }

    fun todayTitle(now: Long): String {
        val s = SimpleDateFormat("EEEE, d MMMM", ru).format(Date(now))
        return s.replaceFirstChar { it.uppercase() }
    }
}

package com.joy.dateping

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

data class DateEvent(
    val id: Long,
    var title: String,
    var note: String,
    var category: Int, // 0=Birthday, 1=Task, 2=Anniversary, 3=Custom
    var customCategory: String = "",
    var year: Int,
    var month: Int, // 1..12
    var day: Int,   // 1..31
    var hour: Int,
    var minute: Int,
    var remindMode: Int, // 0=Same day, 1=1 day before, 2=Both
    var isAlarm: Boolean,
    var isNotify: Boolean = true,
    var repeatYearly: Boolean,
    var done: Boolean = false
)

object EventStore {
    private const val PREFS = "dateping_prefs"
    private const val KEY_EVENTS = "events_json"

    fun loadAll(ctx: Context): ArrayList<DateEvent> {
        val list = ArrayList<DateEvent>()
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_EVENTS, "[]") ?: "[]"
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val isAlarm = o.optBoolean("isAlarm", false)
                val isNotify = if (o.has("isNotify")) o.optBoolean("isNotify", true) else !isAlarm
                list.add(
                    DateEvent(
                        id = o.getLong("id"),
                        title = o.getString("title"),
                        note = o.optString("note", ""),
                        category = o.optInt("category", 1),
                        customCategory = o.optString("customCategory", ""),
                        year = o.getInt("year"),
                        month = o.getInt("month"),
                        day = o.getInt("day"),
                        hour = o.optInt("hour", 9),
                        minute = o.optInt("minute", 0),
                        remindMode = o.optInt("remindMode", 2),
                        isAlarm = isAlarm,
                        isNotify = isNotify,
                        repeatYearly = o.optBoolean("repeatYearly", false),
                        done = o.optBoolean("done", false)
                    )
                )
            }
        } catch (_: Exception) {
        }
        return list
    }

    fun saveAll(ctx: Context, list: List<DateEvent>) {
        val arr = JSONArray()
        for (e in list) {
            val o = JSONObject().apply {
                put("id", e.id)
                put("title", e.title)
                put("note", e.note)
                put("category", e.category)
                put("customCategory", e.customCategory)
                put("year", e.year)
                put("month", e.month)
                put("day", e.day)
                put("hour", e.hour)
                put("minute", e.minute)
                put("remindMode", e.remindMode)
                put("isAlarm", e.isAlarm)
                put("isNotify", e.isNotify)
                put("repeatYearly", e.repeatYearly)
                put("done", e.done)
            }
            arr.put(o)
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_EVENTS, arr.toString())
            .apply()
    }

    fun exportJson(ctx: Context): String {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_EVENTS, "[]") ?: "[]"
    }

    fun importJson(ctx: Context, jsonStr: String): Boolean {
        return try {
            val arr = JSONArray(jsonStr.trim())
            val testList = ArrayList<DateEvent>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val isAlarm = o.optBoolean("isAlarm", false)
                val isNotify = if (o.has("isNotify")) o.optBoolean("isNotify", true) else !isAlarm
                testList.add(
                    DateEvent(
                        id = o.optLong("id", System.currentTimeMillis() + i),
                        title = o.getString("title"),
                        note = o.optString("note", ""),
                        category = o.optInt("category", 1),
                        customCategory = o.optString("customCategory", ""),
                        year = o.getInt("year"),
                        month = o.getInt("month"),
                        day = o.getInt("day"),
                        hour = o.optInt("hour", 9),
                        minute = o.optInt("minute", 0),
                        remindMode = o.optInt("remindMode", 2),
                        isAlarm = isAlarm,
                        isNotify = isNotify,
                        repeatYearly = o.optBoolean("repeatYearly", false),
                        done = o.optBoolean("done", false)
                    )
                )
            }
            saveAll(ctx, testList)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun nextOccurrenceCalendar(e: DateEvent, fromNow: Calendar = Calendar.getInstance()): Calendar {
        val cal = Calendar.getInstance()
        val todayStart = (fromNow.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        if (e.repeatYearly) {
            val curYear = fromNow.get(Calendar.YEAR)
            cal.set(Calendar.YEAR, curYear)
            cal.set(Calendar.MONTH, e.month - 1)
            val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            cal.set(Calendar.DAY_OF_MONTH, e.day.coerceAtMost(maxDay))
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)

            if (cal.before(todayStart)) {
                cal.set(Calendar.YEAR, curYear + 1)
                val nextMax = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                cal.set(Calendar.DAY_OF_MONTH, e.day.coerceAtMost(nextMax))
            }
        } else {
            cal.set(Calendar.YEAR, e.year)
            cal.set(Calendar.MONTH, e.month - 1)
            val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            cal.set(Calendar.DAY_OF_MONTH, e.day.coerceAtMost(maxDay))
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
        }
        return cal
    }

    fun daysUntil(e: DateEvent): Int {
        val today = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val target = nextOccurrenceCalendar(e, today)
        val diffMs = target.timeInMillis - today.timeInMillis
        return (diffMs / (24L * 60L * 60L * 1000L)).toInt()
    }

    fun upcomingAge(e: DateEvent): Int? {
        if (e.category != 0 || e.year < 1900) return null
        val nextCal = nextOccurrenceCalendar(e)
        val age = nextCal.get(Calendar.YEAR) - e.year
        return if (age in 1..130) age else null
    }

    fun categoryEmoji(cat: Int): String = when (cat) {
        0 -> "🎂"
        1 -> "📌"
        2 -> "💐"
        else -> "🏷"
    }

    fun categoryLabel(e: DateEvent): String = when (e.category) {
        0 -> "জন্মদিন"
        1 -> "জরুরি কাজ"
        2 -> "বার্ষিকী"
        else -> if (e.customCategory.isNotBlank()) e.customCategory else "কাস্টম"
    }

    fun categoryLabel(cat: Int): String = when (cat) {
        0 -> "জন্মদিন"
        1 -> "জরুরি কাজ"
        2 -> "বার্ষিকী"
        else -> "কাস্টম"
    }

    fun formatTime(hour: Int, minute: Int): String {
        val amPm = if (hour < 12) "AM" else "PM"
        val h12 = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        return String.format(Locale.US, "%02d:%02d %s", h12, minute, amPm)
    }

    fun formatDate(year: Int, month: Int, day: Int): String {
        val months = arrayOf(
            "জানু", "ফেব্রু", "মার্চ", "এপ্রিল", "মে", "জুন",
            "জুলাই", "আগস্ট", "সেপ্টে", "অক্টো", "নভে", "ডিসে"
        )
        val mName = months.getOrElse(month - 1) { "" }
        return "$day $mName, $year"
    }
}

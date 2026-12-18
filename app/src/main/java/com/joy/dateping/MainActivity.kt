package com.joy.dateping

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Calendar

class MainActivity : Activity() {

    private val allEvents = ArrayList<DateEvent>()
    private val shownEvents = ArrayList<DateEvent>()
    private var filterMode = 0 // 0=All, 1=Birthdays, 2=Tasks

    private lateinit var listView: ListView
    private lateinit var tvEmpty: TextView
    private lateinit var btnTabAll: Button
    private lateinit var btnTabBday: Button
    private lateinit var btnTabTask: Button

    private val adapter = EventAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        requestNotifPermIfNeeded()
        AlarmScheduler.rescheduleAll(this)
        reloadEvents()
    }

    private fun requestNotifPermIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 301)
            }
        }
    }

    private fun reloadEvents() {
        allEvents.clear()
        allEvents.addAll(EventStore.loadAll(this))
        allEvents.sortWith(compareBy<DateEvent> { it.done }.thenBy { EventStore.daysUntil(it) })
        applyFilter()
    }

    private fun applyFilter() {
        shownEvents.clear()
        for (e in allEvents) {
            when (filterMode) {
                1 -> if (e.category == 0 || e.category == 2) shownEvents.add(e)
                2 -> if (e.category == 1 || e.category == 3) shownEvents.add(e)
                else -> shownEvents.add(e)
            }
        }
        updateTabStyles()
        adapter.notifyDataSetChanged()
    }

    private fun updateTabStyles() {
        val tabs = listOf(btnTabAll to 0, btnTabBday to 1, btnTabTask to 2)
        for ((btn, idx) in tabs) {
            val active = filterMode == idx
            btn.background = roundBg(if (active) "#2563EB" else "#161B22", 14, if (active) "#60A5FA" else "#26303D")
            btn.setTextColor(Color.parseColor(if (active) "#FFFFFF" else "#94A3B8"))
        }
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B1020"))
            setPadding(dp(16), dp(30), dp(16), dp(12))
        }

        // Top Bar
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(
            makeText("📅 DatePing", 22f, "#F8FAFC", bold = true),
            LinearLayout.LayoutParams(0, -2, 1f)
        )
        val btnBackup = makeChip("ব্যাকআপ", "#161B22", "#94A3B8") { showBackupDialog() }
        top.addView(btnBackup, LinearLayout.LayoutParams(-2, -2).apply { rightMargin = dp(8) })

        val btnAdd = makeChip("+ যোগ করুন", "#2563EB", "#FFFFFF") { showAddEditDialog(null) }
        top.addView(btnAdd)
        root.addView(top)

        root.addView(makeText("জন্মদিন ও জরুরি কাজের তারিখ মনে করিয়ে দেবে সময়মতো", 12.5f, "#94A3B8").apply {
            setPadding(0, dp(4), 0, dp(12))
        })

        // Filter Tabs
        val tabRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(8))
        }
        btnTabAll = makeChip("সবগুলো", "#2563EB", "#FFFFFF") { filterMode = 0; applyFilter() }
        btnTabBday = makeChip("🎂 জন্মদিন", "#161B22", "#94A3B8") { filterMode = 1; applyFilter() }
        btnTabTask = makeChip("📌 কাজ", "#161B22", "#94A3B8") { filterMode = 2; applyFilter() }
        tabRow.addView(btnTabAll, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(6) })
        tabRow.addView(btnTabBday, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(6) })
        tabRow.addView(btnTabTask, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(tabRow)

        // List
        tvEmpty = makeText("এখনো কোনো তারিখ যোগ করা হয়নি।\nওপরের '+ যোগ করুন' বাটনে ট্যাপ করুন।", 14f, "#64748B").apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(48), 0, dp(48))
        }
        listView = ListView(this).apply {
            divider = null
            selector = ColorDrawable(Color.TRANSPARENT)
            clipToPadding = false
            setPadding(0, dp(6), 0, dp(12))
            adapter = this@MainActivity.adapter
            emptyView = tvEmpty
            setOnItemClickListener { _, _, pos, _ ->
                showEventActionsDialog(shownEvents[pos])
            }
        }
        root.addView(listView, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(tvEmpty)

        setContentView(root)
    }

    private fun showEventActionsDialog(e: DateEvent) {
        val options = ArrayList<String>()
        options.add("এডিট করুন")
        options.add(if (e.done) "আবার সক্রিয় করুন" else "সম্পন্ন হিসেবে চিহ্নিত করুন")
        if (e.category == 0) options.add("শুভ জন্মদিন মেসেজ শেয়ার / কপি")
        options.add("মুছে ফেলুন")

        AlertDialog.Builder(this)
            .setTitle("${EventStore.categoryEmoji(e.category)} ${e.title}")
            .setItems(options.toTypedArray()) { _, which ->
                when (options[which]) {
                    "এডিট করুন" -> showAddEditDialog(e)
                    "সম্পন্ন হিসেবে চিহ্নিত করুন", "আবার সক্রিয় করুন" -> {
                        val idx = allEvents.indexOfFirst { it.id == e.id }
                        if (idx >= 0) {
                            allEvents[idx].done = !allEvents[idx].done
                            EventStore.saveAll(this, allEvents)
                            if (allEvents[idx].done) AlarmScheduler.cancelForEvent(this, e.id)
                            else AlarmScheduler.scheduleForEvent(this, allEvents[idx])
                            reloadEvents()
                        }
                    }
                    "শুভ জন্মদিন মেসেজ শেয়ার / কপি" -> {
                        val wish = "শুভ জন্মদিন! 🎉🎂 অনেক অনেক শুভেচ্ছা ও ভালোবাসা রইল।"
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, wish)
                        }
                        startActivity(Intent.createChooser(share, "শুভেচ্ছা পাঠান"))
                    }
                    "মুছে ফেলুন" -> {
                        AlarmScheduler.cancelForEvent(this, e.id)
                        allEvents.removeAll { it.id == e.id }
                        EventStore.saveAll(this, allEvents)
                        reloadEvents()
                    }
                }
            }
            .show()
    }

    private fun showAddEditDialog(existing: DateEvent?) {
        val cal = Calendar.getInstance()
        var selYear = existing?.year ?: cal.get(Calendar.YEAR)
        var selMonth = existing?.month ?: (cal.get(Calendar.MONTH) + 1)
        var selDay = existing?.day ?: cal.get(Calendar.DAY_OF_MONTH)
        var selHour = existing?.hour ?: 9
        var selMin = existing?.minute ?: 0
        var selCat = existing?.category ?: 0
        var selRemindMode = existing?.remindMode ?: 2

        val scroll = ScrollView(this)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(8))
        }

        val etTitle = EditText(this).apply {
            hint = "নাম বা কাজের বিবরণ (যেমন: মায়ের জন্মদিন)"
            setText(existing?.title ?: "")
        }
        val etNote = EditText(this).apply {
            hint = "ছোট নোট (ঐচ্ছিক)"
            setText(existing?.note ?: "")
        }
        box.addView(etTitle)
        box.addView(etNote)

        // Category Row
        box.addView(makeText("ধরন বাছুন:", 13f, "#64748B", bold = true).apply { setPadding(0, dp(10), 0, dp(6)) })
        val catBtns = ArrayList<Button>()
        val catRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val catLabels = listOf("🎂 জন্মদিন", "📌 কাজ", "💐 বার্ষিকী", "✏️ কাস্টম")

        val etCustomCat = EditText(this).apply {
            hint = "কাস্টম ধরনের নাম লিখুন (যেমন: পূজা, পরীক্ষা)"
            setText(existing?.customCategory ?: "")
            visibility = if (selCat == 3) View.VISIBLE else View.GONE
        }

        val cbRepeat = CheckBox(this).apply {
            text = "প্রতি বছর রিপিট হবে (জন্মদিন/বার্ষিকী)"
            isChecked = existing?.repeatYearly ?: (selCat == 0 || selCat == 2)
        }

        fun refreshCatBtns() {
            for (i in catBtns.indices) {
                val active = i == selCat
                catBtns[i].setBackgroundColor(Color.parseColor(if (active) "#2563EB" else "#E2E8F0"))
                catBtns[i].setTextColor(Color.parseColor(if (active) "#FFFFFF" else "#1E293B"))
            }
            etCustomCat.visibility = if (selCat == 3) View.VISIBLE else View.GONE
        }
        for (i in catLabels.indices) {
            val b = Button(this).apply {
                text = catLabels[i]
                textSize = 11f
                isAllCaps = false
                minWidth = 0
                minimumWidth = 0
                setPadding(dp(6), dp(6), dp(6), dp(6))
                setOnClickListener {
                    selCat = i
                    if (existing == null) cbRepeat.isChecked = (i == 0 || i == 2)
                    refreshCatBtns()
                }
            }
            catBtns.add(b)
            catRow.addView(b, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(4) })
        }
        refreshCatBtns()
        box.addView(catRow)
        box.addView(etCustomCat, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })

        // Date & Time pickers
        val dtRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(12), 0, dp(4))
        }
        val btnDate = Button(this).apply {
            text = EventStore.formatDate(selYear, selMonth, selDay)
            isAllCaps = false
            setOnClickListener {
                DatePickerDialog(this@MainActivity, { _, y, m, d ->
                    selYear = y; selMonth = m + 1; selDay = d
                    text = EventStore.formatDate(selYear, selMonth, selDay)
                }, selYear, selMonth - 1, selDay).show()
            }
        }
        val btnTime = Button(this).apply {
            text = EventStore.formatTime(selHour, selMin)
            isAllCaps = false
            setOnClickListener {
                TimePickerDialog(this@MainActivity, { _, h, min ->
                    selHour = h; selMin = min
                    text = EventStore.formatTime(selHour, selMin)
                }, selHour, selMin, false).show()
            }
        }
        dtRow.addView(btnDate, LinearLayout.LayoutParams(0, -2, 1.3f).apply { rightMargin = dp(6) })
        dtRow.addView(btnTime, LinearLayout.LayoutParams(0, -2, 1f))
        box.addView(dtRow)

        // Remind Mode
        box.addView(makeText("কখন মনে করিয়ে দেবে:", 13f, "#64748B", bold = true).apply { setPadding(0, dp(10), 0, dp(6)) })
        val remBtns = ArrayList<Button>()
        val remRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val remLabels = listOf("ওই দিন", "১ দিন আগে", "দুটোই")
        fun refreshRemBtns() {
            for (i in remBtns.indices) {
                val active = i == selRemindMode
                remBtns[i].setBackgroundColor(Color.parseColor(if (active) "#10B981" else "#E2E8F0"))
                remBtns[i].setTextColor(Color.parseColor(if (active) "#FFFFFF" else "#1E293B"))
            }
        }
        for (i in remLabels.indices) {
            val b = Button(this).apply {
                text = remLabels[i]
                textSize = 11.5f
                isAllCaps = false
                minWidth = 0
                minimumWidth = 0
                setPadding(dp(6), dp(6), dp(6), dp(6))
                setOnClickListener {
                    selRemindMode = i
                    refreshRemBtns()
                }
            }
            remBtns.add(b)
            remRow.addView(b, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(4) })
        }
        refreshRemBtns()
        box.addView(remRow)

        // Independent Alarm Mode & Notification Mode checkboxes (pick one or both)
        val cbAlarm = CheckBox(this).apply {
            text = "⏰ অ্যালার্ম মোড (রিংটোন ও ভাইব্রেশন বাজবে)"
            isChecked = existing?.isAlarm ?: false
        }
        val cbNotify = CheckBox(this).apply {
            text = "🔔 নোটিফিকেশন মোড (সাউন্ডসহ নোটিফিকেশন)"
            isChecked = existing?.isNotify ?: true
        }
        box.addView(cbAlarm, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        box.addView(cbNotify)
        box.addView(cbRepeat)

        scroll.addView(box)

        AlertDialog.Builder(this)
            .setTitle(if (existing == null) "নতুন তারিখ যোগ করুন" else "তারিখ এডিট করুন")
            .setView(scroll)
            .setPositiveButton("সেভ করুন") { _, _ ->
                val title = etTitle.text.toString().trim()
                if (title.isEmpty()) {
                    Toast.makeText(this, "দয়া করে একটি নাম বা বিবরণ লিখুন", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val wantAlarm = cbAlarm.isChecked
                val wantNotify = cbNotify.isChecked
                if (!wantAlarm && !wantNotify) {
                    Toast.makeText(this, "অন্তত অ্যালার্ম অথবা নোটিফিকেশন বেছে নিন", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val customCat = if (selCat == 3) etCustomCat.text.toString().trim() else ""
                val note = etNote.text.toString().trim()
                val ev = if (existing == null) {
                    DateEvent(
                        id = System.currentTimeMillis(),
                        title = title,
                        note = note,
                        category = selCat,
                        customCategory = customCat,
                        year = selYear,
                        month = selMonth,
                        day = selDay,
                        hour = selHour,
                        minute = selMin,
                        remindMode = selRemindMode,
                        isAlarm = wantAlarm,
                        isNotify = wantNotify,
                        repeatYearly = cbRepeat.isChecked,
                        done = false
                    ).also { allEvents.add(it) }
                } else {
                    existing.apply {
                        this.title = title
                        this.note = note
                        this.category = selCat
                        this.customCategory = customCat
                        this.year = selYear
                        this.month = selMonth
                        this.day = selDay
                        this.hour = selHour
                        this.minute = selMin
                        this.remindMode = selRemindMode
                        this.isAlarm = wantAlarm
                        this.isNotify = wantNotify
                        this.repeatYearly = cbRepeat.isChecked
                        this.done = false
                    }
                }
                EventStore.saveAll(this, allEvents)
                AlarmScheduler.scheduleForEvent(this, ev)
                reloadEvents()
                Toast.makeText(this, "রিমাইন্ডার সেট হয়েছে", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("বাতিল", null)
            .show()
    }

    private fun showBackupDialog() {
        val options = arrayOf("ব্যাকআপ কপি করুন (Clipboard)", "ব্যাকআপ থেকে রিস্টোর করুন")
        AlertDialog.Builder(this)
            .setTitle("ব্যাকআপ ও রিস্টোর")
            .setItems(options) { _, which ->
                if (which == 0) {
                    val json = EventStore.exportJson(this)
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("DatePing Backup", json))
                    Toast.makeText(this, "সব তারিখ ক্লিপবোর্ডে কপি হয়েছে", Toast.LENGTH_SHORT).show()
                } else {
                    val et = EditText(this).apply { hint = "এখানে ব্যাকআপ টেক্সট পেস্ট করুন" }
                    AlertDialog.Builder(this)
                        .setTitle("রিস্টোর করুন")
                        .setView(et)
                        .setPositiveButton("রিস্টোর") { _, _ ->
                            if (EventStore.importJson(this, et.text.toString())) {
                                AlarmScheduler.rescheduleAll(this)
                                reloadEvents()
                                Toast.makeText(this, "সফলভাবে রিস্টোর হয়েছে", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(this, "সঠিক ব্যাকআপ ডাটা নয়", Toast.LENGTH_SHORT).show()
                            }
                        }
                        .setNegativeButton("বাতিল", null)
                        .show()
                }
            }
            .show()
    }

    private fun makeChip(label: String, bg: String, fg: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 12f
            isAllCaps = false
            setTextColor(Color.parseColor(fg))
            background = roundBg(bg, 14)
            minWidth = 0
            minimumWidth = 0
            minHeight = 0
            minimumHeight = 0
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setOnClickListener { onClick() }
        }
    }

    private fun makeText(txt: String, size: Float, colorHex: String, bold: Boolean = false): TextView {
        return TextView(this).apply {
            text = txt
            textSize = size
            setTextColor(Color.parseColor(colorHex))
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }
    }

    private fun roundBg(colorHex: String, radiusDp: Int, strokeHex: String? = null): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(colorHex))
            cornerRadius = dp(radiusDp).toFloat()
            if (strokeHex != null) setStroke(dp(1), Color.parseColor(strokeHex))
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

    private inner class EventAdapter : BaseAdapter() {
        override fun getCount(): Int = shownEvents.size
        override fun getItem(pos: Int): Any = shownEvents[pos]
        override fun getItemId(pos: Int): Long = shownEvents[pos].id

        override fun getView(pos: Int, convertView: View?, parent: ViewGroup?): View {
            val e = shownEvents[pos]
            val days = EventStore.daysUntil(e)
            val age = EventStore.upcomingAge(e)

            val wrap = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, 0, 0, dp(10))
            }

            val isUrgent = !e.done && days in 0..1
            val card = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = roundBg(
                    when {
                        e.done -> "#111827"
                        isUrgent -> "#172554"
                        else -> "#131B2E"
                    },
                    16,
                    when {
                        e.done -> "#1F2937"
                        isUrgent -> "#3B82F6"
                        else -> "#24304A"
                    }
                )
            }

            val left = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL }
            val titleTv = makeText(
                "${EventStore.categoryEmoji(e.category)} ${e.title}",
                15f,
                if (e.done) "#64748B" else "#F8FAFC",
                bold = true
            ).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }

            val remStr = when (e.remindMode) {
                0 -> "ওই দিন"
                1 -> "১ দিন আগে"
                else -> "আগের দিন + ওই দিন"
            }
            val typeStr = when {
                e.isAlarm && e.isNotify -> "⏰ অ্যালার্ম + 🔔 নোটিফিকেশন"
                e.isAlarm -> "⏰ অ্যালার্ম"
                else -> "🔔 নোটিফিকেশন"
            }
            val catTag = if (e.category == 3 && e.customCategory.isNotBlank()) " • ${e.customCategory}" else ""
            val dateLine = "${EventStore.formatDate(e.year, e.month, e.day)} • ${EventStore.formatTime(e.hour, e.minute)}$catTag"
            val sub1 = makeText(dateLine, 12f, "#94A3B8")
            val sub2Text = buildString {
                append("$remStr • $typeStr")
                if (age != null) append(" • $age বছর হবে")
            }
            val sub2 = makeText(sub2Text, 11.5f, "#60A5FA")

            left.addView(titleTv)
            left.addView(sub1)
            left.addView(sub2)
            card.addView(left, LinearLayout.LayoutParams(0, -2, 1f))

            val badgeText = when {
                e.done -> "সম্পন্ন"
                days == 0 -> "আজই!"
                days == 1 -> "আগামীকাল"
                days < 0 -> "${-days} দিন আগে"
                else -> "$days দিন বাকি"
            }
            val badgeColor = when {
                e.done -> "#64748B"
                days == 0 -> "#34D399"
                days == 1 -> "#FBBF24"
                else -> "#CBD5E1"
            }
            val badgeTv = makeText(badgeText, 12f, badgeColor, bold = true).apply {
                setPadding(dp(8), 0, 0, 0)
            }
            card.addView(badgeTv)

            wrap.addView(card)
            return wrap
        }
    }
}

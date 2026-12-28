package com.aymankhalil.captainpro

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * كابتن برو — نسخة طبق الأصل من «مدير السيارة الذكي» (ayman-car):
 * نفس الهيدر والشاشات والبنود والحسابات والألوان، مع تغييرين فقط:
 * «إيداع السيارة» أصبحت «الدخل اليومي»، وأُضيف بند مصروف «عمولة التطبيق»
 * مع خانة اسم شركة اختيارية. البيانات محفوظة محلياً، من غير إنترنت.
 */
class MainActivity : Activity() {

    data class Tx(val id: Long, val type: String, val amount: Double, val date: String,
                  val company: String, val note: String, val odometer: Long)
    data class Cat(val key: String, val label: String, val icon: String, val color: String)

    private val cats = listOf(
        Cat("fuel", "بنزين ووقود", "⛽", "#F59E0B"),
        Cat("engine_oil", "تغيير زيت محرك وفلتر", "💧", "#059669"),
        Cat("gearbox_oil", "تغيير زيت جيربوكس وفلتر", "⚙️", "#4F46E5"),
        Cat("maintenance", "صيانة وقطع غيار", "🔧", "#E11D48"),
        Cat("garage", "إيجار الساحة / الجراج", "🏠", "#9333EA"),
        Cat("wash", "غسيل ونظافة يومية", "✨", "#0891B2"),
        Cat("commission", "عمولة التطبيق", "🧾", "#0F766E"),
        Cat("other", "مصاريف أخرى (تراخيص / كارتة / إكسسوارات)", "💵", "#334155")
    )
    private fun cat(key: String) = cats.firstOrNull { it.key == key }

    private lateinit var content: LinearLayout
    private lateinit var headerOdo: TextView
    private var txs: MutableList<Tx> = mutableListOf()
    private var odometer = 0L
    private var engineInterval = 5000L
    private var engineLast = 0L
    private var gearboxInterval = 40000L
    private var gearboxLast = 0L
    private var historyFilter = "all"
    private var iconSize = "medium" // small | medium (الأقرب للأصل) | large
    private var uiSize = "medium" // حجم الخط والكروت: small | medium (مقاسات الأصل) | large
    private var currentTab = "home"
    private var reportYear = ""
    private lateinit var rootLayout: LinearLayout
    private var bottomBarView: View? = null

    private val slate900 = c("#0F172A"); private val slate800 = c("#1E293B")
    private val slate100 = c("#F1F5F9"); private val slate500 = c("#64748B")
    private val blue600 = c("#2563EB"); private val emerald600 = c("#059669")
    private val rose600 = c("#E11D48"); private val amber500 = c("#F59E0B")
    private fun c(h: String) = Color.parseColor(h)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadAll()
        buildRoot()
        showHome()
    }

    private fun buildRoot() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(slate100)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        root.addView(header())
        val scroll = ScrollView(this)
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(14), dp(14), dp(20))
        }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        bottomBarView = bottomBar()
        root.addView(bottomBarView)
        rootLayout = root
        setContentView(root)
    }

    private fun showCurrentTab() {
        when (currentTab) {
            "history" -> showHistory()
            "reports" -> showReports()
            "settings" -> showSettings()
            "add" -> showAddExpense()
            else -> showHome()
        }
    }

    // عامل حجم الخط والكروت: المتوسط = مقاسات التطبيق الأصلي، الكبير قريب من الشكل الحالي قبل التصغير
    private fun uiFactor(): Float = when (uiSize) { "small" -> 0.85f; "large" -> 1.3f; else -> 1f }
    private fun dp(v: Int): Int {
        val scaled = (v * uiFactor() * resources.displayMetrics.density).toInt()
        return if (v > 0 && scaled < 1) 1 else scaled
    }
    // الخط بوحدة dp مش sp، عشان تكبير خط الموبايل ما يضخمش التطبيق ويكسر النصوص زي ما حصل
    private fun TextView.setUiTextSize(size: Float) =
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, size * uiFactor())
    // أحجام الأيقونات: المتوسط مطابق لمقاسات الأصل (بنود 32، حركات 40، شريط سفلي 18)
    private fun iconBoxDp(kind: String): Int = when (kind) {
        "cat" -> when (iconSize) { "small" -> 24; "large" -> 48; else -> 34 }
        "tx" -> when (iconSize) { "small" -> 28; "large" -> 56; else -> 42 }
        "oil" -> when (iconSize) { "small" -> 28; "large" -> 54; else -> 42 }
        else -> 40
    }
    private fun iconTextSp(kind: String): Float = when (kind) {
        "cat" -> when (iconSize) { "small" -> 11f; "large" -> 22f; else -> 16f }
        "tx" -> when (iconSize) { "small" -> 12f; "large" -> 24f; else -> 17f }
        "oil" -> when (iconSize) { "small" -> 13f; "large" -> 24f; else -> 18f }
        "nav" -> when (iconSize) { "small" -> 14f; "large" -> 24f; else -> 19f }
        else -> 16f
    }
    private fun num(v: Number): String =
        NumberFormat.getNumberInstance(Locale.US).apply { maximumFractionDigits = 0 }.format(v)
    private fun money(v: Double) = num(v) + " ج.م"
    private fun today() = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    private fun monthPrefix() = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
    private fun yearPrefix() = SimpleDateFormat("yyyy", Locale.US).format(Date())
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun bg(color: Int, radius: Int = 20, stroke: Int = 0, strokeColor: Int = 0) =
        GradientDrawable().apply {
            setColor(color); cornerRadius = dp(radius).toFloat()
            if (stroke > 0) setStroke(dp(stroke), strokeColor)
        }

    private fun tv(text: String, size: Float = 15f, color: Int = slate800, bold: Boolean = false) =
        TextView(this).apply {
            this.text = text; setUiTextSize(size); setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun card(dark: Boolean = false) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = bg(if (dark) slate900 else Color.WHITE, 24)
        setPadding(dp(14), dp(14), dp(14), dp(14))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
    }

    private fun row(vararg views: View) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        views.forEach { addView(it) }
    }
    private fun weighted(v: View, w: Float = 1f) =
        LinearLayout.LayoutParams(0, -2, w).also { v.layoutParams = it }

    private fun bigButton(text: String, color: Int, action: () -> Unit) = Button(this).apply {
        this.text = text; setUiTextSize(15f); setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
        background = bg(color, 16); setPadding(0, dp(11), 0, dp(11))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) }
        setOnClickListener { action() }
    }

    private fun input(hint: String, numeric: Boolean = false, decimal: Boolean = false) =
        EditText(this).apply {
            this.hint = hint; setUiTextSize(15f); setTextColor(slate800)
            background = bg(Color.WHITE, 16, 1, c("#CBD5E1"))
            setPadding(dp(12), dp(9), dp(12), dp(9))
            if (numeric) inputType = InputType.TYPE_CLASS_NUMBER or
                if (decimal) InputType.TYPE_NUMBER_FLAG_DECIMAL else 0
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) }
        }

    private fun label(text: String, color: Int = slate500) =
        tv(text, 13f, color, true).apply { setPadding(0, dp(4), 0, dp(4)) }

    private fun dateField(initial: String = today()): EditText {
        val f = input("التاريخ *")
        f.setText(initial); f.isFocusable = false
        f.setOnClickListener {
            val parts = f.text.toString().split("-").mapNotNull { it.toIntOrNull() }
            val cal = Calendar.getInstance()
            if (parts.size == 3) cal.set(parts[0], parts[1] - 1, parts[2])
            DatePickerDialog(this, { _, y, m, d ->
                f.setText(String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d))
            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
        }
        return f
    }

    // ---------- الهيدر والشريط السفلي (زي الأصل) ----------
    private fun header(): View {
        val dateAr = SimpleDateFormat("EEEE، d MMMM yyyy", Locale("ar", "EG")).format(Date())
        headerOdo = tv("", 14f, c("#FBBF24"), true)
        val odoCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = bg(slate800, 18, 1, c("#334155"))
            setPadding(dp(14), dp(8), dp(14), dp(8))
            addView(tv("العداد الحالي", 11f, c("#94A3B8")))
            addView(headerOdo)
            setOnClickListener { updateOdometerDialog() }
        }
        refreshHeaderOdo()
        val icon = ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
        }
        val titles = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(12), 0)
            addView(tv("كابتن برو", 17f, Color.WHITE, true))
            addView(tv(dateAr, 11f, c("#94A3B8")))
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                setColor(slate900)
                cornerRadii = floatArrayOf(0f, 0f, 0f, 0f,
                    dp(24).toFloat(), dp(24).toFloat(), dp(24).toFloat(), dp(24).toFloat())
            }
            setPadding(dp(16), dp(14), dp(16), dp(18))
            addView(icon); addView(titles, LinearLayout.LayoutParams(0, -2, 1f)); addView(odoCard)
        }
    }
    private fun refreshHeaderOdo() { if (::headerOdo.isInitialized) headerOdo.text = "${num(odometer)} كم" }

    private fun updateOdometerDialog() {
        val f = input("القراءة الحالية للعداد (كم)", numeric = true).apply { setText(odometer.toString()) }
        AlertDialog.Builder(this).setTitle("تحديث قراءة العداد").setView(f)
            .setPositiveButton("تحديث") { _, _ ->
                val v = f.text.toString().toLongOrNull()
                if (v != null && v >= 0) { odometer = v; saveAll(); refreshHeaderOdo(); showHome(); toast("تم تحديث العداد ✅") }
                else toast("ادخل قراءة صحيحة")
            }.setNegativeButton("إلغاء", null).show()
    }

    private fun bottomBar(): View {
        fun item(tab: String, icon: String, text: String, action: () -> Unit) = LinearLayout(this).apply {
            val active = currentTab == tab
            val color = if (active) blue600 else c("#94A3B8")
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(4)); isClickable = true
            addView(tv(icon, iconTextSp("nav"), color).apply { gravity = Gravity.CENTER })
            addView(tv(text, 11f, color, true).apply { gravity = Gravity.CENTER })
            setOnClickListener { action() }
        }
        val plus = Button(this).apply {
            text = "+"; setUiTextSize(26f); setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
            background = bg(blue600, 20)
            layoutParams = LinearLayout.LayoutParams(dp(56), dp(56))
                .apply { setMargins(dp(6), 0, dp(6), 0) }
            translationY = -dp(12).toFloat()
            setOnClickListener { showAddExpense() }
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.WHITE); setPadding(dp(6), dp(6), dp(6), dp(6))
            addView(item("home", "🏠", "الرئيسية") { showHome() }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(item("history", "☰", "السجل الشامل") { showHistory() }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(plus)
            addView(item("reports", "📊", "التقارير") { showReports() }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(item("settings", "⚙️", "الإعدادات") { showSettings() }, LinearLayout.LayoutParams(0, -2, 1f))
        }
    }

    private fun refreshBottomBar() {
        if (!::rootLayout.isInitialized) return
        bottomBarView?.let { rootLayout.removeView(it) }
        bottomBarView = bottomBar()
        rootLayout.addView(bottomBarView)
    }
    private fun setTab(tab: String) { currentTab = tab; refreshBottomBar() }

    // ---------- حسابات ----------
    private fun sums(filter: (Tx) -> Boolean): Triple<Double, Double, Double> {
        val income = txs.filter { it.type == "income" && filter(it) }.sumOf { it.amount }
        val expense = txs.filter { it.type != "income" && filter(it) }.sumOf { it.amount }
        return Triple(income, expense, income - expense)
    }

    private fun oilCard(title: String, icon: String, iconColor: String, last: Long, interval: Long, barColor: Int, warnThreshold: Long = 500): View {
        val next = last + interval
        val remaining = next - odometer
        val used = if (interval > 0) ((odometer - last).toDouble() / interval * 100) else 0.0
        val pct = min(100, max(0, used.toInt()))
        val overdue = remaining <= 0
        val warn = !overdue && remaining < warnThreshold
        val badgeText = when { overdue -> "تجاوز الموعد!"; warn -> "اقترب الموعد"; else -> "حالة آمنة" }
        val badgeBg = when { overdue -> rose600; warn -> amber500; else -> c("#D1FAE5") }
        val badgeFg = when { overdue -> Color.WHITE; warn -> Color.WHITE; else -> c("#047857") }
        val iconBox = tv(icon, iconTextSp("oil"), c(iconColor)).apply {
            gravity = Gravity.CENTER
            background = bg(if (iconColor == "#059669") c("#D1FAE5") else c("#E0E7FF"), 14)
            layoutParams = LinearLayout.LayoutParams(dp(iconBoxDp("oil")), dp(iconBoxDp("oil")))
        }
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(12), 0)
            addView(tv(title, 14f, slate800, true))
            addView(tv("آخر تغيير: ${num(last)} كم | القادم: ${num(next)} كم", 11f, slate500))
        }
        val badge = tv(badgeText, 12f, badgeFg, true).apply {
            background = bg(badgeBg, 14); setPadding(dp(12), dp(5), dp(12), dp(5))
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; background = bg(slate100, 8)
            layoutParams = LinearLayout.LayoutParams(-1, dp(10)).apply { topMargin = dp(8) }
            val fill = View(this@MainActivity).apply {
                background = bg(if (overdue) rose600 else if (warn) amber500 else barColor, 8)
            }
            // RTL: التعبئة من اليمين زي الأصل
            addView(fill, LinearLayout.LayoutParams(0, -1, pct.toFloat()))
            addView(View(this@MainActivity), LinearLayout.LayoutParams(0, -1, (100 - pct).toFloat()))
        }
        return card().apply {
            addView(row(iconBox, texts.also { weighted(it) }, badge))
            val remText = when {
                overdue -> "متأخر بـ ${num(-remaining)} كم! يجب التغيير فوراً"
                warn -> "متبقي: ${num(remaining)} كم فقط"
                else -> "متبقي: ${num(remaining)} كم"
            }
            addView(row(
                tv(remText, 14f, if (overdue) rose600 else c("#047857"), true).also { weighted(it) },
                tv("$pct%", 13f, slate500)
            ).apply { setPadding(0, dp(10), 0, 0) })
            addView(bar)
        }
    }

    private fun txRow(tx: Tx, deletable: Boolean = false): View {
        val isIncome = tx.type == "income"
        val category = cat(tx.type)
        val iconBox = tv(if (isIncome) "👛" else category?.icon ?: "💵", iconTextSp("tx"), Color.WHITE).apply {
            gravity = Gravity.CENTER
            background = bg(if (isIncome) emerald600 else c(category?.color ?: "#334155"), 14)
            layoutParams = LinearLayout.LayoutParams(dp(iconBoxDp("tx")), dp(iconBoxDp("tx")))
        }
        val titleText = when {
            isIncome -> "الدخل اليومي"
            tx.type == "commission" && tx.company.isNotBlank() -> "عمولة التطبيق — ${tx.company}"
            else -> category?.label ?: tx.type
        }
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, dp(10), 0)
            if (isIncome) addView(tv("الدخل اليومي", 11f, c("#047857"), true).apply {
                background = bg(c("#A7F3D0"), 10); setPadding(dp(8), dp(2), dp(8), dp(2))
            })
            addView(tv(titleText, 13f, slate800, true))
            addView(tv(tx.date, 12f, slate500))
            if (tx.note.isNotBlank()) addView(tv(tx.note, 12f, slate500))
            if (!isIncome && tx.odometer > 0) addView(tv("${num(tx.odometer)} كم", 12f, c("#92400E"), true).apply {
                background = bg(c("#FEF3C7"), 10); setPadding(dp(8), dp(2), dp(8), dp(2))
            })
        }
        val amount = tv((if (isIncome) "+" else "-") + money(tx.amount), 14f,
            if (isIncome) emerald600 else rose600, true)
        val views = mutableListOf<View>(iconBox, texts.also { weighted(it) }, amount)
        if (deletable) views.add(tv("🗑️", 16f, c("#94A3B8")).apply {
            setPadding(dp(10), dp(8), dp(2), dp(8)); isClickable = true
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity).setTitle("حذف الحركة؟")
                    .setMessage("هتتمسح الحركة دي نهائياً.")
                    .setPositiveButton("احذف") { _, _ -> txs.remove(tx); saveAll(); showHistory(); toast("اتحذفت") }
                    .setNegativeButton("تراجع", null).show()
            }
        })
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = bg(if (isIncome) c("#ECFDF5") else c("#F8FAFC"), 16, 1,
                if (isIncome) c("#A7F3D0") else c("#E2E8F0"))
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) }
            views.forEach { addView(it) }
        }
    }

    // ---------- الرئيسية ----------
    private fun showHome() {
        setTab("home")
        content.removeAllViews()
        content.addView(row(
            tv("🔔 متابعة الزيوت والصيانة الدورية", 14f, slate800, true).also { weighted(it) },
            tv("ضبط المسافات", 13f, blue600, true).apply {
                isClickable = true; setOnClickListener { showSettings() }
            }
        ).apply { setPadding(0, 0, 0, dp(10)) })
        content.addView(oilCard("زيت المحرك والفلتر", "💧", "#059669", engineLast, engineInterval, c("#10B981")))
        content.addView(oilCard("زيت الجيربوكس الأوتوماتيك والفلتر", "⚙️", "#4F46E5", gearboxLast, gearboxInterval, c("#6366F1"), warnThreshold = 2000))

        // كارت الدخل اليومي الغامق (كان: إضافة مصروف / إيداع للسيارة)
        val amount = input("المبلغ (ج.م)", numeric = true, decimal = true).apply {
            setTextColor(Color.WHITE); setHintTextColor(c("#94A3B8"))
            background = bg(slate800, 16, 1, c("#334155"))
        }
        val date = dateField().apply {
            setTextColor(Color.WHITE); background = bg(slate800, 16, 1, c("#334155"))
        }
        val quick = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(50, 100, 200, 500).forEach { v ->
            quick.addView(Button(this).apply {
                text = "+$v"; setUiTextSize(14f); setTextColor(c("#34D399")); typeface = Typeface.DEFAULT_BOLD
                background = bg(slate800, 14, 1, c("#334155"))
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), 0, dp(3), dp(10)) }
                setOnClickListener {
                    val cur = amount.text.toString().toDoubleOrNull() ?: 0.0
                    amount.setText(num(cur + v))
                }
            })
        }
        content.addView(card(dark = true).apply {
            addView(tv("👛 الدخل اليومي", 14f, Color.WHITE, true))
            addView(tv("أدخل دخل اليوم من الرحلات في أي تاريخ", 11f, c("#94A3B8"))
                .apply { setPadding(0, dp(4), 0, dp(12)) })
            addView(row(amount.also { weighted(it, 1.4f) },
                View(this@MainActivity).apply { layoutParams = LinearLayout.LayoutParams(dp(10), 1) },
                date.also { weighted(it, 1f) }))
            addView(quick)
            addView(bigButton("➕ إضافة الدخل اليومي", emerald600) {
                val v = amount.text.toString().replace(",", "").toDoubleOrNull()
                if (v == null || v <= 0) { toast("ادخل مبلغ صحيح"); return@bigButton }
                txs.add(Tx(System.currentTimeMillis(), "income", v, date.text.toString(), "", "", 0))
                saveAll(); toast("تمت إضافة الدخل اليومي ✅"); showHome()
            })
        })

        // ملخص ميزانية الشهر الحالي
        val (income, expense, net) = sums { it.date.startsWith(monthPrefix()) }
        val monthName = SimpleDateFormat("MMMM yyyy", Locale("ar", "EG")).format(Date())
        fun statBox(title: String, value: Double, color: Int) = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = bg(c("#F8FAFC"), 16, 1, c("#E2E8F0"))
            setPadding(dp(14), dp(12), dp(14), dp(12))
            addView(tv(title, 12f, slate500, true))
            addView(tv(money(value), 16f, color, true))
        }
        content.addView(card().apply {
            addView(row(tv("📊 ملخص ميزانية الشهر الحالي", 14f, slate800, true).also { weighted(it) },
                tv(monthName, 12f, slate500)))
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                background = bg(if (net >= 0) c("#ECFDF5") else c("#FFF1F2"), 18)
                setPadding(dp(16), dp(14), dp(16), dp(14))
                layoutParams = LinearLayout.LayoutParams(-1, -2)
                    .apply { topMargin = dp(12); bottomMargin = dp(12) }
                addView(tv(if (net >= 0) "المتبقي من ميزانية الشهر (فائض)" else "العجز في ميزانية الشهر",
                    13f, if (net >= 0) c("#047857") else rose600, true))
                addView(tv("↗ " + money(net), 24f, if (net >= 0) emerald600 else rose600, true))
            })
            addView(row(
                statBox("إجمالي الدخل اليومي المضاف", income, emerald600).also { weighted(it) },
                View(this@MainActivity).apply { layoutParams = LinearLayout.LayoutParams(dp(10), 1) },
                statBox("إجمالي المصروفات الفعلية", expense, rose600).also { weighted(it) }
            ))
        })

        content.addView(card().apply {
            addView(row(tv("🕐 أحدث العمليات المسجلة", 14f, slate800, true).also { weighted(it) },
                tv("السجل الشامل", 13f, blue600, true).apply {
                    isClickable = true; setOnClickListener { showHistory() }
                }).apply { setPadding(0, 0, 0, dp(12)) })
            val recent = txs.sortedWith(compareByDescending<Tx> { it.date }.thenByDescending { it.id }).take(5)
            if (recent.isEmpty()) addView(tv("لا توجد عمليات مسجلة بعد", 14f, slate500))
            recent.forEach { addView(txRow(it)) }
        })
    }

    // ---------- تسجيل مصروف ----------
    private fun showAddExpense() {
        setTab("add")
        content.removeAllViews()
        var selected = "fuel"
        val catButtons = mutableMapOf<String, LinearLayout>()
        val company = input("اسم الشركة (اختياري) — مثال: أوبر / كريم / إندرايف")
        val companyLabel = label("اسم الشركة (اختياري):")
        val oilLife = input("صلاحية الزيت الجديد (كم)", numeric = true)
        val oilLabel = label("صلاحية الزيت الجديد (كم):")
        val oilHint = tv("سيتم تصفير عداد هذا الزيت وضبط التنبيه القادم تلقائياً.", 12f, slate500)
        var odoGroupRef: LinearLayout? = null
        fun refreshSelection() {
            catButtons.forEach { (key, view) ->
                view.background = if (key == selected) bg(c("#EFF6FF"), 18, 2, blue600)
                                  else bg(Color.WHITE, 18, 1, c("#E2E8F0"))
            }
            val isCommission = selected == "commission"
            company.visibility = if (isCommission) View.VISIBLE else View.GONE
            companyLabel.visibility = company.visibility
            val isOil = selected == "engine_oil" || selected == "gearbox_oil"
            oilLife.visibility = if (isOil) View.VISIBLE else View.GONE
            oilLabel.visibility = oilLife.visibility; oilHint.visibility = oilLife.visibility
            if (isOil) oilLife.setText((if (selected == "engine_oil") engineInterval else gearboxInterval).toString())
            val needsOdo = selected in listOf("fuel", "engine_oil", "gearbox_oil", "maintenance")
            odoGroupRef?.visibility = if (needsOdo) View.VISIBLE else View.GONE
        }
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        cats.chunked(2).forEach { pair ->
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEach { category ->
                val cell = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(10), dp(10), dp(10), dp(10)); isClickable = true
                    layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                        .apply { setMargins(dp(4), dp(4), dp(4), dp(4)) }
                    addView(tv(category.icon, iconTextSp("cat"), Color.WHITE).apply {
                        gravity = Gravity.CENTER; background = bg(c(category.color), 12)
                        layoutParams = LinearLayout.LayoutParams(dp(iconBoxDp("cat")), dp(iconBoxDp("cat")))
                    })
                    addView(tv(category.label, 12f, slate800, true)
                        .apply { setPadding(dp(10), 0, 0, 0) })
                    setOnClickListener { selected = category.key; refreshSelection() }
                }
                catButtons[category.key] = cell
                r.addView(cell)
            }
            if (pair.size == 1) r.addView(View(this), LinearLayout.LayoutParams(0, -2, 1f))
            grid.addView(r)
        }
        val amount = input("0.00", numeric = true, decimal = true)
        val date = dateField()
        val odoField = input("قراءة العداد", numeric = true).apply { setText(odometer.toString()) }
        val note = input("مثال: تفويلة 92، فلتر زيت أصلي، غسيل كيماوي...")
        content.addView(card().apply {
            addView(tv("🧾 تسجيل مصروف أو صيانة جديدة", 16f, slate800, true))
            addView(label("اختر نوع المصروف أو الصيانة:"))
            addView(grid)
            addView(row(
                LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(label("المبلغ المدفوع (ج.م) *")); addView(amount)
                }.also { weighted(it) },
                View(this@MainActivity).apply { layoutParams = LinearLayout.LayoutParams(dp(10), 1) },
                LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(label("التاريخ *")); addView(date)
                }.also { weighted(it) }
            ))
            addView(companyLabel); addView(company)
            addView(LinearLayout(this@MainActivity).apply {
                odoGroupRef = this
                orientation = LinearLayout.VERTICAL; background = bg(c("#FFFBEB"), 16, 1, c("#FDE68A"))
                setPadding(dp(14), dp(12), dp(14), dp(4))
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
                addView(row(
                    tv("🕐 قراءة العداد الحالية (كم) *", 14f, c("#92400E"), true).also { weighted(it) },
                    tv("آخر قراءة: ${num(odometer)} كم", 12f, c("#92400E"), true).apply {
                        background = bg(c("#FDE68A"), 10); setPadding(dp(8), dp(3), dp(8), dp(3))
                    }
                ))
                addView(odoField); addView(oilLabel); addView(oilLife); addView(oilHint)
            })
            addView(label("تفاصيل / ملاحظات (اختياري)")); addView(note)
            addView(bigButton("✔ حفظ المصروف", blue600) {
                val v = amount.text.toString().replace(",", "").toDoubleOrNull()
                if (v == null || v <= 0) { toast("ادخل المبلغ المدفوع"); return@bigButton }
                val needsOdo = selected in listOf("fuel", "engine_oil", "gearbox_oil", "maintenance")
                val odo = if (needsOdo) odoField.text.toString().toLongOrNull() ?: 0L else 0L
                if (needsOdo && odo < odometer) {
                    toast("خطأ: قراءة العداد أقل من العداد الحالي (${num(odometer)})!")
                    return@bigButton
                }
                txs.add(Tx(System.currentTimeMillis(), selected, v, date.text.toString(),
                    if (selected == "commission") company.text.toString().trim() else "",
                    note.text.toString().trim(), odo))
                if (needsOdo) odometer = odo
                if (selected == "engine_oil") {
                    engineLast = odo
                    oilLife.text.toString().toLongOrNull()?.let { if (it > 0) engineInterval = it }
                }
                if (selected == "gearbox_oil") {
                    gearboxLast = odo
                    oilLife.text.toString().toLongOrNull()?.let { if (it > 0) gearboxInterval = it }
                }
                saveAll(); refreshHeaderOdo(); toast("تم حفظ المصروف ✅"); showHome()
            })
        })
        refreshSelection()
    }

    // ---------- السجل الشامل ----------
    private fun showHistory() {
        setTab("history")
        content.removeAllViews()
        val filters = listOf(
            "all" to "الكل", "income" to "الدخل اليومي", "fuel" to "بنزين",
            "oils" to "زيوت وصيانة", "commission" to "عمولة التطبيق", "garage_wash" to "ساحة وغسيل"
        )
        fun matches(tx: Tx) = when (historyFilter) {
            "all" -> true
            "income" -> tx.type == "income"
            "fuel" -> tx.type == "fuel"
            "oils" -> tx.type in listOf("engine_oil", "gearbox_oil", "maintenance")
            "commission" -> tx.type == "commission"
            else -> tx.type in listOf("garage", "wash")
        }
        val shown = txs.filter { matches(it) }
            .sortedWith(compareByDescending<Tx> { it.date }.thenByDescending { it.id })
        val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val scrollChips = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
        }
        filters.forEach { (key, text) ->
            val active = historyFilter == key
            chips.addView(Button(this).apply {
                this.text = text; setUiTextSize(12f); typeface = Typeface.DEFAULT_BOLD
                setTextColor(when { active -> Color.WHITE; key == "income" -> c("#047857"); else -> slate500 })
                background = bg(when { active -> slate900; key == "income" -> c("#ECFDF5"); else -> c("#F1F5F9") }, 12)
                layoutParams = LinearLayout.LayoutParams(-2, -2).apply { setMargins(dp(3), 0, dp(3), 0) }
                setOnClickListener { historyFilter = key; showHistory() }
            })
        }
        scrollChips.addView(chips)
        content.addView(card().apply {
            addView(row(tv("السجل الشامل", 16f, slate800, true).also { weighted(it) },
                tv("${shown.size} حركة", 12f, slate500, true).apply {
                    background = bg(c("#F1F5F9"), 12); setPadding(dp(10), dp(4), dp(10), dp(4))
                }).apply { setPadding(0, 0, 0, dp(12)) })
            addView(scrollChips)
            if (shown.isEmpty()) addView(tv("لا توجد حركات في هذا التصنيف", 14f, slate500))
            shown.forEach { addView(txRow(it, deletable = true)) }
        })
    }

    // ---------- التقارير ----------
    private fun showReports() {
        setTab("reports")
        content.removeAllViews()
        if (reportYear.isBlank()) reportYear = yearPrefix()
        val year = reportYear
        val years = (txs.map { it.date.take(4) } + yearPrefix()).distinct().sortedDescending()
        content.addView(card().apply {
            addView(row(tv("تقرير العام المالي:", 14f, slate800, true).also { weighted(it) },
                LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    years.forEach { y ->
                        addView(Button(this@MainActivity).apply {
                            text = y; setUiTextSize(12f); typeface = Typeface.DEFAULT_BOLD
                            setTextColor(if (y == year) Color.WHITE else blue600)
                            background = bg(if (y == year) blue600 else c("#EFF6FF"), 12)
                            layoutParams = LinearLayout.LayoutParams(-2, -2)
                                .apply { setMargins(dp(3), 0, dp(3), 0) }
                            setOnClickListener { reportYear = y; showReports() }
                        })
                    }
                }))
        })
        val (yIncome, yExpense, yNet) = sums { it.date.startsWith(year) }
        content.addView(card(dark = true).apply {
            addView(row(tv("صافي ميزانية عام $year", 15f, c("#CBD5E1"), true).also { weighted(it) },
                tv(if (yNet >= 0) "فائض سنوي" else "عجز سنوي", 12f, c("#6EE7B7"), true).apply {
                    background = bg(c("#065F46"), 14); setPadding(dp(12), dp(5), dp(12), dp(5))
                }))
            addView(tv(money(yNet), 30f, if (yNet >= 0) c("#34D399") else c("#FB7185"), true)
                .apply { setPadding(0, dp(8), 0, dp(8)) })
            addView(row(
                LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(tv("إجمالي الدخل اليومي طوال العام", 12f, c("#94A3B8")))
                    addView(tv(money(yIncome), 18f, Color.WHITE, true))
                }.also { weighted(it) },
                LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(tv("إجمالي المصروف طوال العام", 12f, c("#94A3B8")))
                    addView(tv(money(yExpense), 18f, c("#FB7185"), true))
                }.also { weighted(it) }
            ))
        })

        // كشف الحساب الشهري
        val months = txs.filter { it.date.startsWith(year) }.map { it.date.take(7) }.distinct().sortedDescending()
        content.addView(card().apply {
            addView(tv("📅 كشف الحساب الشهري (الدخل مقابل المصروف)", 14f, slate800, true)
                .apply { setPadding(0, 0, 0, dp(12)) })
            if (months.isEmpty()) addView(tv("لا توجد بيانات بعد", 14f, slate500))
            months.forEach { m ->
                val (inc, exp, net) = sums { it.date.startsWith(m) }
                val parsed = runCatching {
                    val d = SimpleDateFormat("yyyy-MM", Locale.US).parse(m)!!
                    SimpleDateFormat("MMMM yyyy", Locale("ar", "EG")).format(d)
                }.getOrDefault(m)
                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    background = bg(c("#F8FAFC"), 16, 1, c("#E2E8F0"))
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) }
                    addView(LinearLayout(this@MainActivity).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(tv(parsed, 15f, slate800, true))
                        addView(tv("الدخل: ${num(inc)}  |  المصروف: ${num(exp)}", 12f, slate500))
                    }.also { weighted(it) })
                    addView(LinearLayout(this@MainActivity).apply {
                        orientation = LinearLayout.VERTICAL
                        background = bg(if (net >= 0) c("#ECFDF5") else c("#FFF1F2"), 14, 1,
                            if (net >= 0) c("#A7F3D0") else c("#FECDD3"))
                        setPadding(dp(12), dp(8), dp(12), dp(8))
                        addView(tv(if (net >= 0) "فائض متبقي" else "عجز", 11f,
                            if (net >= 0) c("#047857") else rose600, true))
                        addView(tv((if (net >= 0) "+" else "") + money(net), 16f,
                            if (net >= 0) emerald600 else rose600, true))
                    })
                })
            }
        })

        // توزيع المصاريف حسب الفئة (العام الحالي)
        val totals = cats.map { category ->
            category to txs.filter { it.type == category.key && it.date.startsWith(year) }.sumOf { it.amount }
        }.filter { it.second > 0 }.sortedByDescending { it.second }
        content.addView(card().apply {
            addView(tv("📊 توزيع المصاريف حسب الفئة", 14f, slate800, true)
                .apply { setPadding(0, 0, 0, dp(12)) })
            if (totals.isEmpty()) addView(tv("لا توجد مصاريف هذا العام بعد", 14f, slate500))
            totals.forEach { (category, total) ->
                val pct = if (yExpense > 0) (total / yExpense * 100).toInt() else 0
                addView(row(tv(category.label, 14f, slate800, true).also { weighted(it) },
                    tv("${money(total)} ($pct%)", 14f, slate800, true)))
                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL; background = bg(c("#F1F5F9"), 8)
                    layoutParams = LinearLayout.LayoutParams(-1, dp(10))
                        .apply { topMargin = dp(6); bottomMargin = dp(14) }
                    addView(View(this@MainActivity).apply { background = bg(c(category.color), 8) },
                        LinearLayout.LayoutParams(0, -1, pct.toFloat()))
                    addView(View(this@MainActivity), LinearLayout.LayoutParams(0, -1, (100 - pct).toFloat()))
                })
            }
        })
    }

    // ---------- الإعدادات ----------
    private fun showSettings() {
        setTab("settings")
        content.removeAllViews()
        val odo = input("قراءة العداد الحالية", numeric = true).apply { setText(odometer.toString()) }
        val eInterval = input("مسافة التغيير", numeric = true).apply { setText(engineInterval.toString()) }
        val eLast = input("عداد آخر تغيير", numeric = true).apply { setText(engineLast.toString()) }
        val gInterval = input("مسافة التغيير", numeric = true).apply { setText(gearboxInterval.toString()) }
        val gLast = input("عداد آخر تغيير", numeric = true).apply { setText(gearboxLast.toString()) }
        fun twoFields(l1: String, f1: EditText, l2: String, f2: EditText) = row(
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; addView(label(l1)); addView(f1)
            }.also { weighted(it) },
            View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(10), 1) },
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; addView(label(l2)); addView(f2)
            }.also { weighted(it) }
        )
        content.addView(card().apply {
            addView(tv("🎛️ ضبط العداد ومواعيد الزيوت", 16f, slate800, true))
            addView(label("قراءة العداد الحالية للسيارة (كم):")); addView(odo)
            addView(tv("إعدادات زيت المحرك والفلتر:", 15f, emerald600, true))
            addView(twoFields("مسافة التغيير (كم):", eInterval, "عداد آخر تغيير (كم):", eLast))
            addView(tv("إعدادات زيت الجيربوكس الأوتوماتيك والفلتر:", 15f, c("#4338CA"), true))
            addView(twoFields("مسافة التغيير (كم):", gInterval, "عداد آخر تغيير (كم):", gLast))
            addView(bigButton("حفظ الإعدادات", slate900) {
                odometer = odo.text.toString().toLongOrNull() ?: odometer
                engineInterval = eInterval.text.toString().toLongOrNull()?.takeIf { it > 0 } ?: engineInterval
                engineLast = eLast.text.toString().toLongOrNull() ?: engineLast
                gearboxInterval = gInterval.text.toString().toLongOrNull()?.takeIf { it > 0 } ?: gearboxInterval
                gearboxLast = gLast.text.toString().toLongOrNull() ?: gearboxLast
                saveAll(); refreshHeaderOdo(); toast("تم حفظ الإعدادات ✅"); showHome()
            })
        })
        content.addView(card().apply {
            addView(tv("🔠 حجم الأيقونات", 16f, slate800, true))
            addView(tv("اختر الحجم اللي يريح عينك، وهيتطبق على طول في كل الشاشات.",
                13f, slate500).apply { setPadding(0, dp(8), 0, dp(14)) })
            addView(row(*listOf("small" to "صغير", "medium" to "متوسط", "large" to "كبير").map { (key, text) ->
                Button(this@MainActivity).apply {
                    this.text = text; setUiTextSize(13f); typeface = Typeface.DEFAULT_BOLD
                    val active = iconSize == key
                    setTextColor(if (active) Color.WHITE else slate500)
                    background = bg(if (active) blue600 else c("#F1F5F9"), 14)
                    layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                        .apply { setMargins(dp(3), 0, dp(3), 0) }
                    setOnClickListener {
                        iconSize = key; saveAll(); refreshBottomBar(); showSettings()
                        toast("حجم الأيقونات: $text ✅")
                    }
                } as View
            }.toTypedArray()))
            addView(tv("معاينة:", 13f, slate500, true).apply { setPadding(0, dp(14), 0, dp(6)) })
            addView(row(*listOf("⛽" to "#F59E0B", "💧" to "#059669", "🧾" to "#0F766E", "👛" to "#059669").map { (ic, col) ->
                tv(ic, iconTextSp("tx"), Color.WHITE).apply {
                    gravity = Gravity.CENTER; background = bg(c(col), 14)
                    layoutParams = LinearLayout.LayoutParams(dp(iconBoxDp("tx")), dp(iconBoxDp("tx")))
                        .apply { setMargins(dp(4), 0, dp(4), 0) }
                } as View
            }.toTypedArray()))
        })
        content.addView(card().apply {
            addView(tv("🔤 حجم الخط والكروت", 15f, slate800, true))
            addView(tv("اختر الحجم اللي يريح عينك، وهيتطبق على طول في كل الشاشات.",
                12f, slate500).apply { setPadding(0, dp(6), 0, dp(12)) })
            addView(row(*listOf("small" to "صغير", "medium" to "متوسط", "large" to "كبير").map { (key, text) ->
                Button(this@MainActivity).apply {
                    this.text = text; setUiTextSize(13f); typeface = Typeface.DEFAULT_BOLD
                    val active = uiSize == key
                    setTextColor(if (active) Color.WHITE else slate500)
                    background = bg(if (active) blue600 else c("#F1F5F9"), 14)
                    layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                        .apply { setMargins(dp(3), 0, dp(3), 0) }
                    setOnClickListener {
                        uiSize = key; saveAll(); buildRoot(); showCurrentTab()
                        toast("حجم الخط والكروت: $text ✅")
                    }
                } as View
            }.toTypedArray()))
            addView(tv("معاينة:", 12f, slate500, true).apply { setPadding(0, dp(12), 0, dp(6)) })
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL; background = bg(c("#F8FAFC"), 16, 1, c("#E2E8F0"))
                setPadding(dp(14), dp(12), dp(14), dp(12))
                addView(tv("زيت المحرك والفلتر", 14f, slate800, true))
                addView(tv("آخر تغيير: 183,868 كم | القادم: 193,868 كم", 11f, slate500))
                addView(tv("متبقي: 5,311 كم", 14f, c("#047857"), true))
            })
        })
        content.addView(card().apply {
            addView(tv("🗄️ النسخ الاحتياطي ونقل البيانات", 16f, slate800, true))
            addView(tv("يتم حفظ جميع بياناتك تلقائياً في ذاكرة هاتفك لتعمل بنسبة 100% بدون إنترنت. " +
                "ويمكنك تصدير نسخة احتياطية أو استعادتها في أي وقت.", 13f, slate500)
                .apply { setPadding(0, dp(8), 0, dp(14)) })
            addView(row(
                bigButton("⬇ تصدير نسخة", emerald600) { exportBackup() }.also { weighted(it) },
                View(this@MainActivity).apply { layoutParams = LinearLayout.LayoutParams(dp(10), 1) },
                bigButton("⬆ استعادة نسخة", blue600) { importBackup() }.also { weighted(it) }
            ))
            addView(Button(this@MainActivity).apply {
                text = "مسح جميع البيانات والبدء بسجل جديد"; setUiTextSize(14f); setTextColor(rose600)
                typeface = Typeface.DEFAULT_BOLD; background = bg(c("#FFF1F2"), 16, 1, c("#FECDD3"))
                setPadding(0, dp(14), 0, dp(14))
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) }
                setOnClickListener {
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("تأكيد مسح جميع البيانات؟")
                        .setMessage("سيتم حذف جميع حركات الدخل اليومي والمصاريف المسجلة والبدء بسجل فارغ تماماً. ننصح بتصدير نسخة احتياطية أولاً.")
                        .setPositiveButton("نعم، امسح الكل") { _, _ ->
                            txs.clear(); odometer = 0; engineLast = 0; gearboxLast = 0
                            saveAll(); refreshHeaderOdo(); toast("اتمسحت جميع البيانات"); showHome()
                        }
                        .setNegativeButton("تراجع", null).show()
                }
            })
        })
    }

    // ---------- النسخ الاحتياطي ----------
    private fun backupJson(): String {
        val arr = JSONArray()
        txs.forEach { tx -> arr.put(JSONObject().apply {
            put("id", tx.id); put("type", tx.type); put("amount", tx.amount); put("date", tx.date)
            put("company", tx.company); put("note", tx.note); put("odometer", tx.odometer)
        }) }
        return JSONObject().apply {
            put("app", "captain-pro"); put("transactions", arr)
            put("settings", JSONObject().apply {
                put("odometer", odometer); put("engineInterval", engineInterval)
                put("engineLast", engineLast); put("gearboxInterval", gearboxInterval)
                put("gearboxLast", gearboxLast); put("iconSize", iconSize); put("uiSize", uiSize)
            })
        }.toString(2)
    }
    private fun exportBackup() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); type = "application/json"
            putExtra(Intent.EXTRA_TITLE, "captain-pro-backup-${today()}.json")
        }
        startActivityForResult(intent, 41)
    }
    private fun importBackup() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); type = "*/*"
        }
        startActivityForResult(intent, 42)
    }
    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri: Uri = data?.data ?: return
        if (resultCode != RESULT_OK) return
        runCatching {
            if (requestCode == 41) {
                contentResolver.openOutputStream(uri)?.use { it.write(backupJson().toByteArray()) }
                toast("تم تصدير النسخة الاحتياطية ✅")
            } else if (requestCode == 42) {
                val text = contentResolver.openInputStream(uri)?.bufferedReader()?.readText() ?: ""
                val obj = JSONObject(text)
                val arr = obj.optJSONArray("transactions") ?: JSONArray()
                val restored = mutableListOf<Tx>()
                for (i in 0 until arr.length()) restored.add(parseTx(arr.getJSONObject(i)))
                obj.optJSONObject("settings")?.let { s ->
                    odometer = s.optLong("odometer", odometer)
                    engineInterval = s.optLong("engineInterval", engineInterval)
                    engineLast = s.optLong("engineLast", engineLast)
                    gearboxInterval = s.optLong("gearboxInterval", gearboxInterval)
                    gearboxLast = s.optLong("gearboxLast", gearboxLast)
                    iconSize = s.optString("iconSize", iconSize)
                    uiSize = s.optString("uiSize", uiSize)
                }
                txs = restored; saveAll(); refreshHeaderOdo(); toast("تمت استعادة النسخة ✅"); showHome()
            }
        }.onFailure { toast("حصلت مشكلة في الملف، جرّب تاني") }
    }

    // ---------- الحفظ المحلي ----------
    private fun parseTx(o: JSONObject): Tx {
        var type = o.optString("type")
        // ترحيل بيانات النسخة الأولى (v0.1.0)
        type = when (type) {
            "عمولة الشركة" -> "commission"
            "بنزين ووقود" -> "fuel"
            "صيانة وقطع غيار" -> "maintenance"
            "غسيل ونظافة" -> "wash"
            "إيجار ساحة / جراج" -> "garage"
            "مصاريف أخرى" -> "other"
            else -> type
        }
        return Tx(o.optLong("id"), type, o.optDouble("amount"), o.optString("date"),
            o.optString("company"), o.optString("note"), o.optLong("odometer"))
    }
    private fun saveAll() {
        val arr = JSONArray()
        txs.forEach { tx -> arr.put(JSONObject().apply {
            put("id", tx.id); put("type", tx.type); put("amount", tx.amount); put("date", tx.date)
            put("company", tx.company); put("note", tx.note); put("odometer", tx.odometer)
        }) }
        getSharedPreferences("captain_pro", Context.MODE_PRIVATE).edit()
            .putString("transactions", arr.toString())
            .putLong("odometer", odometer).putLong("engineInterval", engineInterval)
            .putLong("engineLast", engineLast).putLong("gearboxInterval", gearboxInterval)
            .putLong("gearboxLast", gearboxLast).putString("iconSize", iconSize)
            .putString("uiSize", uiSize).apply()
    }
    private fun loadAll() {
        val prefs = getSharedPreferences("captain_pro", Context.MODE_PRIVATE)
        odometer = prefs.getLong("odometer", 0)
        engineInterval = prefs.getLong("engineInterval", 5000)
        engineLast = prefs.getLong("engineLast", 0)
        gearboxInterval = prefs.getLong("gearboxInterval", 40000)
        gearboxLast = prefs.getLong("gearboxLast", 0)
        iconSize = prefs.getString("iconSize", "medium") ?: "medium"
        if (iconSize !in listOf("small", "medium", "large")) iconSize = "medium"
        uiSize = prefs.getString("uiSize", "medium") ?: "medium"
        if (uiSize !in listOf("small", "medium", "large")) uiSize = "medium"
        txs = mutableListOf()
        runCatching {
            val arr = JSONArray(prefs.getString("transactions", "[]") ?: "[]")
            for (i in 0 until arr.length()) txs.add(parseTx(arr.getJSONObject(i)))
        }
    }
}

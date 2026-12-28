package com.aymankhalil.captainpro

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * كابتن برو — Captain Pro
 * تطبيق كباتن النقل الذكي: الدخل اليومي، المصاريف (بنزين، عمولة الشركة مع اسم
 * شركة اختياري، صيانة، غسيل، ساحة/جراج، أخرى)، وصافي ربح اليوم والشهر.
 * محوّل من «مدير السيارة الذكي» بنفس روح التصميم: عربي RTL، هيدر غامق،
 * أزرق أساسي، أخضر للدخل، أحمر للمصاريف، كروت بيضاء بحواف دائرية.
 * البيانات محفوظة محلياً فقط، من غير حسابات ولا إنترنت.
 */
class MainActivity : Activity() {

    data class Tx(
        val id: Long,
        val type: String,      // "income" أو بند المصروف
        val amount: Double,
        val date: String,      // yyyy-MM-dd
        val company: String,   // اسم الشركة (اختياري)
        val note: String
    )

    private val expenseTypes = listOf(
        "بنزين ووقود",
        "عمولة الشركة",
        "صيانة وقطع غيار",
        "غسيل ونظافة",
        "إيجار ساحة / جراج",
        "مصاريف أخرى"
    )

    private lateinit var content: LinearLayout
    private var txs: MutableList<Tx> = mutableListOf()

    // ألوان التطبيق الأصلي (مدير السيارة الذكي)
    private val slate900 = Color.parseColor("#0F172A")
    private val slate800 = Color.parseColor("#1E293B")
    private val slate100 = Color.parseColor("#F1F5F9")
    private val slate500 = Color.parseColor("#64748B")
    private val blue600 = Color.parseColor("#2563EB")
    private val emerald600 = Color.parseColor("#059669")
    private val rose600 = Color.parseColor("#E11D48")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        txs = load()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(slate100)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        root.addView(header())
        val scroll = ScrollView(this)
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(24))
        }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(bottomBar())
        setContentView(root)
        showHome()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun header(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(slate900)
        setPadding(dp(20), dp(28), dp(20), dp(20))
        addView(TextView(this@MainActivity).apply {
            text = "كابتن برو 🚗"
            textSize = 24f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
        })
        addView(TextView(this@MainActivity).apply {
            text = "الدخل اليومي والمصاريف وصافي الربح"
            textSize = 14f
            setTextColor(Color.parseColor("#CBD5E1"))
        })
    }

    private fun bottomBar(): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        setBackgroundColor(Color.WHITE)
        setPadding(dp(8), dp(8), dp(8), dp(8))
        listOf("الرئيسية" to { showHome() }, "السجل" to { showHistory() }, "التقارير" to { showReports() })
            .forEach { (label, action) ->
                addView(Button(this@MainActivity).apply {
                    text = label
                    setTextColor(blue600)
                    setBackgroundColor(Color.TRANSPARENT)
                    setOnClickListener { action() }
                }, LinearLayout.LayoutParams(0, -2, 1f))
            }
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            setColor(Color.WHITE)
            cornerRadius = dp(20).toFloat()
        }
        setPadding(dp(18), dp(18), dp(18), dp(18))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) }
    }

    private fun title(text: String) = TextView(this).apply {
        this.text = text
        textSize = 17f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(slate800)
    }

    private fun line(label: String, value: String, color: Int = slate800) =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(6), 0, dp(6))
            addView(TextView(this@MainActivity).apply {
                text = label; textSize = 15f; setTextColor(slate500)
            }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(TextView(this@MainActivity).apply {
                text = value; textSize = 16f; typeface = Typeface.DEFAULT_BOLD; setTextColor(color)
            })
        }

    private fun money(v: Double): String =
        NumberFormat.getNumberInstance(Locale("ar", "EG")).format(v) + " ج.م"

    private fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    private fun monthPrefix(): String = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())

    private fun sums(filter: (Tx) -> Boolean): Triple<Double, Double, Double> {
        val income = txs.filter { it.type == "income" && filter(it) }.sumOf { it.amount }
        val expense = txs.filter { it.type != "income" && filter(it) }.sumOf { it.amount }
        return Triple(income, expense, income - expense)
    }

    private fun summaryCard(heading: String, filter: (Tx) -> Boolean): View {
        val (income, expense, net) = sums(filter)
        return card().apply {
            addView(title(heading))
            addView(line("الدخل اليومي", money(income), emerald600))
            addView(line("المصاريف", money(expense), rose600))
            addView(line("صافي الربح", money(net), if (net >= 0) emerald600 else rose600))
        }
    }

    private fun showHome() {
        content.removeAllViews()
        content.addView(summaryCard("ملخص اليوم") { it.date == today() })
        content.addView(summaryCard("ملخص الشهر الحالي") { it.date.startsWith(monthPrefix()) })
        content.addView(Button(this).apply {
            text = "➕ إضافة الدخل اليومي"
            textSize = 17f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply { setColor(emerald600); cornerRadius = dp(14).toFloat() }
            setPadding(0, dp(14), 0, dp(14))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) }
            setOnClickListener { showAdd(income = true) }
        })
        content.addView(Button(this).apply {
            text = "➕ إضافة مصروف"
            textSize = 17f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply { setColor(blue600); cornerRadius = dp(14).toFloat() }
            setPadding(0, dp(14), 0, dp(14))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) }
            setOnClickListener { showAdd(income = false) }
        })
        content.addView(card().apply {
            addView(title("أحدث العمليات"))
            val recent = txs.sortedByDescending { it.id }.take(5)
            if (recent.isEmpty()) addView(line("لا توجد عمليات مسجلة بعد", ""))
            recent.forEach { addView(txRow(it)) }
        })
    }

    private fun txRow(tx: Tx): View {
        val isIncome = tx.type == "income"
        val label = if (isIncome) "الدخل اليومي" else tx.type
        val extra = listOf(tx.company, tx.note).filter { it.isNotBlank() }.joinToString(" — ")
        return line(
            label + if (extra.isNotEmpty()) "\n$extra" else "",
            (if (isIncome) "+" else "-") + money(tx.amount),
            if (isIncome) emerald600 else rose600
        )
    }

    private fun field(hint: String, numeric: Boolean = false) = EditText(this).apply {
        this.hint = hint
        textSize = 16f
        if (numeric) inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) }
    }

    private fun showAdd(income: Boolean) {
        content.removeAllViews()
        val amount = field("المبلغ (ج.م) *", numeric = true)
        val date = field("التاريخ (سنة-شهر-يوم)").apply { setText(today()) }
        val company = field("اسم الشركة (اختياري)")
        val note = field("ملاحظة (اختياري)")
        val typeSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, expenseTypes)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) }
        }
        content.addView(card().apply {
            addView(title(if (income) "إضافة الدخل اليومي" else "إضافة مصروف"))
            if (!income) addView(typeSpinner)
            addView(amount)
            addView(date)
            addView(company)
            addView(note)
            addView(Button(this@MainActivity).apply {
                text = "حفظ"
                textSize = 17f
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    setColor(if (income) emerald600 else blue600); cornerRadius = dp(14).toFloat()
                }
                setPadding(0, dp(14), 0, dp(14))
                setOnClickListener {
                    val value = amount.text.toString().toDoubleOrNull()
                    val d = date.text.toString().trim()
                    if (value == null || value <= 0) {
                        Toast.makeText(this@MainActivity, "ادخل مبلغ صحيح", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    if (!Regex("""\d{4}-\d{2}-\d{2}""").matches(d)) {
                        Toast.makeText(this@MainActivity, "التاريخ بصيغة سنة-شهر-يوم", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    txs.add(
                        Tx(
                            id = System.currentTimeMillis(),
                            type = if (income) "income" else expenseTypes[typeSpinner.selectedItemPosition],
                            amount = value,
                            date = d,
                            company = company.text.toString().trim(),
                            note = note.text.toString().trim()
                        )
                    )
                    save()
                    Toast.makeText(this@MainActivity, "تم الحفظ ✅", Toast.LENGTH_SHORT).show()
                    showHome()
                }
            })
        })
    }

    private fun showHistory() {
        content.removeAllViews()
        content.addView(card().apply {
            addView(title("السجل الشامل"))
            if (txs.isEmpty()) addView(line("لا توجد عمليات مسجلة بعد", ""))
            txs.sortedByDescending { it.id }.forEach { tx ->
                val row = txRow(tx)
                row.setOnLongClickListener {
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("حذف العملية؟")
                        .setMessage("هتتمسح العملية دي نهائياً.")
                        .setPositiveButton("احذف") { _, _ ->
                            txs.remove(tx); save(); showHistory()
                        }
                        .setNegativeButton("تراجع", null)
                        .show()
                    true
                }
                addView(row)
            }
            if (txs.isNotEmpty()) addView(line("اضغط مطولاً على أي عملية لحذفها", ""))
        })
    }

    private fun showReports() {
        content.removeAllViews()
        content.addView(summaryCard("تقرير الشهر الحالي") { it.date.startsWith(monthPrefix()) })
        content.addView(card().apply {
            addView(title("توزيع مصاريف الشهر حسب البند"))
            expenseTypes.forEach { type ->
                val total = txs.filter { it.type == type && it.date.startsWith(monthPrefix()) }.sumOf { it.amount }
                addView(line(type, money(total), if (total > 0) rose600 else slate500))
            }
        })
        val cal = Calendar.getInstance()
        val monthName = SimpleDateFormat("MMMM yyyy", Locale("ar", "EG")).format(cal.time)
        content.addView(card().apply {
            addView(title(monthName))
            addView(line("عدد العمليات هذا الشهر", txs.count { it.date.startsWith(monthPrefix()) }.toString()))
        })
    }

    private fun save() {
        val arr = JSONArray()
        txs.forEach { tx ->
            arr.put(JSONObject().apply {
                put("id", tx.id); put("type", tx.type); put("amount", tx.amount)
                put("date", tx.date); put("company", tx.company); put("note", tx.note)
            })
        }
        getSharedPreferences("captain_pro", Context.MODE_PRIVATE).edit()
            .putString("transactions", arr.toString()).apply()
    }

    private fun load(): MutableList<Tx> {
        val raw = getSharedPreferences("captain_pro", Context.MODE_PRIVATE)
            .getString("transactions", "[]") ?: "[]"
        val list = mutableListOf<Tx>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    Tx(
                        o.optLong("id"), o.optString("type"), o.optDouble("amount"),
                        o.optString("date"), o.optString("company"), o.optString("note")
                    )
                )
            }
        }
        return list
    }
}

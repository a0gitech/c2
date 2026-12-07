package com.cptash.coldroom

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Build
import android.os.SystemClock
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

private data class Product(
    val id: Int, val fa: String, val en: String, val group: String,
    val freeze: Double?, val cpA: Double?, val cpB: Double?, val latent: Double?
)
private data class ProductCategory(val key: String, val labelFa: String)
private data class Point(val model: String, val sst: Double, val sdt: Double, val q: Double, val p: Double)
private data class RespRecord(val group: String, val name: String, val temps: List<String>)
private data class RespResult(val rate: Double?, val note: String)
private data class RespValue(val value: Double, val low: Double, val high: Double)
private data class CondenserModel(val model: String, val dt: Map<String, Double>)
private data class EvaporatorModel(val model: String, val sc1: Double, val sc2: Double, val sc3: Double)
private data class EquipmentSuggestion(val model: String, val units: Int, val perUnit: Double, val total: Double)
private data class Pick(val model: String, val units: Int, val q: Double, val power: Double) {
    val rejection: Double get() = q + power
    val over: Double get() = q
}

class MainActivity : Activity() {
    private val bg = Color.rgb(7, 25, 38)
    private val panel = Color.rgb(15, 41, 58)
    private val panel2 = Color.rgb(22, 54, 72)
    private val mint = Color.rgb(29, 183, 166)
    private val white = Color.rgb(238, 246, 248)
    private val muted = Color.rgb(158, 183, 193)
    private val orange = Color.rgb(255, 183, 77)
    private val fields = linkedMapOf<String, EditText>()
    private var isEnglish = false
    private var restoringUi = false
    private var selectedModePosition = 0
    private lateinit var screen: LinearLayout
    private lateinit var cycleRoot: LinearLayout
    private lateinit var roomRoot: LinearLayout
    private lateinit var roomViewContainer: FrameLayout
    private var roomIsometric = false
    private lateinit var languageSpinner: Spinner
    private lateinit var cycleDiagram: CycleDiagramView
    private val layoutDir get() = if (isEnglish) View.LAYOUT_DIRECTION_LTR else View.LAYOUT_DIRECTION_RTL
    private fun tr(fa: String, en: String): String = if (isEnglish) en else fa
    private fun textOf(fa: String): String = if (isEnglish) englishText[fa] ?: fa else fa
    private val englishText = mapOf(
        "محاسبه بار برودتی" to "Cooling Load Calculator", "نسخه موبایل 0.7.0  •  محاسبات آفلاین" to "Mobile 0.7.0  •  Offline calculations",
        "نوع پروژه" to "Room type", "CHILLER  |  بالای صفر" to "CHILLER  |  Above zero", "FREEZER  |  زیر صفر" to "FREEZER  |  Below zero", "BLAST FREEZER  |  تونل انجماد" to "BLAST FREEZER  |  Freezing tunnel",
        "مبرد" to "Refrigerant", "R507 (داده R22)" to "R507 (using R22 data)", "مشخصات سردخانه" to "Cold room", "ابعاد و دماهای طراحی" to "Room dimensions and design temperatures",
        "محصول و بار ورودی" to "Product and loading", "اطلاعات محصول برای بار پایین‌آوری" to "Product details for pull-down load", "ورودی دستی" to "Manual input", "AUTO برآوردی" to "AUTO estimate",
        "AUTO: موجودی اولیه = حجم اتاق ÷ ۴ تن؛ ورودی روزانه = ۱۰٪ این برآورد. موجودی و مقدار روزانه قابل ویرایش‌اند." to "AUTO: estimated inventory = room volume ÷ 4 tonnes; daily intake = 10% of this estimate. Both values can be edited.",
        "نرخ تنفس خودکار" to "Auto respiration rate", "پارامترهای محاسبه" to "Calculation parameters", "مقادیر اولیه مطابق نسخه دسکتاپ؛ در صورت نیاز ویرایش کنید" to "Initial values follow the desktop edition; edit as needed.",
        "محاسبه بار و پیشنهاد کمپرسور" to "Calculate load and suggest equipment", "طول اتاق (m)" to "Room length (m)", "عرض اتاق (m)" to "Room width (m)", "ارتفاع اتاق (m)" to "Room height (m)",
        "دمای اتاق (°C)" to "Room temperature (°C)", "دمای محیط (°C)" to "Ambient temperature (°C)", "دمای مرجع کف (°C)" to "Floor reference temperature (°C)",
        "موجودی محصول (kg)" to "Product inventory (kg)", "ورودی روزانه (kg/day)" to "Daily intake (kg/day)", "دمای ورودی محصول (°C)" to "Product entering temperature (°C)", "دمای نهایی محصول (°C)" to "Product final temperature (°C)",
        "زمان پایین‌آوری محصول (h)" to "Product pull-down time (h)", "Cp بالای انجماد (kJ/kg.K)" to "Cp above freezing (kJ/kg.K)", "Cp زیر انجماد (kJ/kg.K)" to "Cp below freezing (kJ/kg.K)", "نقطه انجماد (°C)" to "Freezing point (°C)", "گرمای نهان (kJ/kg)" to "Latent heat (kJ/kg)", "درصد گرمای نهان (%)" to "Latent heat fraction (%)", "کارکرد کمپرسور (h/day)" to "Compressor runtime (h/day)",
        "U دیوار (W/m².K)" to "Wall U-value (W/m²·K)", "U سقف (W/m².K)" to "Roof U-value (W/m²·K)", "U کف (W/m².K)" to "Floor U-value (W/m²·K)", "تعویض هوا ACH (per day)" to "Air changes (per day)", "رطوبت نسبی بیرون (%)" to "Outdoor relative humidity (%)", "رطوبت نسبی داخل (%)" to "Indoor relative humidity (%)", "چگالی هوا (kg/m³)" to "Air density (kg/m³)", "روشنایی (W/m²)" to "Lighting (W/m²)", "ساعت روشنایی (h/day)" to "Lighting hours (h/day)", "تعداد افراد" to "Number of people", "بار هر نفر (W)" to "Load per person (W)", "حضور افراد (h/day)" to "Occupancy (h/day)", "توان فن‌ها (W)" to "Fan power (W)", "کارکرد فن‌ها (h/day)" to "Fan runtime (h/day)", "دیفراست (kWh/day)" to "Defrost (kWh/day)", "ضریب اطمینان (%)" to "Safety factor (%)", "تنفس محصول (mW/kg)" to "Product respiration (mW/kg)",
        "همه دسته‌ها" to "All categories", "جست‌وجوی نام فارسی یا انگلیسی" to "Search product name", "انتخاب محصول" to "Select a product", "بستن" to "Close", "مشخصات محصول" to "Product details",
        "ظرفیت نهایی موردنیاز" to "Required cooling capacity", "سهم بارها پیش از ضریب اطمینان" to "Load breakdown before safety factor", "انتقال حرارت" to "Heat transmission", "محصول / پایین‌آوری" to "Product pull-down", "نفوذ هوا" to "Air infiltration", "بار داخلی و دیفراست" to "Internal and defrost loads", "تنفس محصول" to "Product respiration", "پیشنهاد اولیه کمپرسور" to "Initial compressor suggestions", "پیشنهادهای اواپراتور (ظرفیت اسمی):" to "Evaporator suggestions (nominal capacity):",
        "محاسبه انجام شد. ظرفیت‌ها را پیش از انتخاب نهایی با کاتالوگ سازنده تطبیق دهید." to "Calculation complete. Check capacities against the manufacturer's catalog before final selection.", "ورودی‌ها را بررسی کنید." to "Please check the inputs.", "یک محصول انتخاب کنید" to "Select a product", "در نقطه کار انتخاب‌شده، نقطه ظرفیت معتبر در دیتابیس پیدا نشد." to "No valid capacity data was found for this operating point.", "برای این نقطه، دادهٔ کندانسور در کاتالوگ پیدا نشد." to "No condenser data was found for this operating point.", "برای این حالت، دادهٔ اواپراتور مناسب پیدا نشد." to "No suitable evaporator data was found for this mode.", "پیدا نشد" to "not found",
        "نرخ تنفس دستی وارد شده است؛ برای برگشت به دیتابیس، دکمهٔ خودکار را بزنید." to "Manual respiration rate entered. Tap Auto to use the database value.", "این محصول زنده و تازه نیست؛ بار تنفس برای آن اعمال نمی‌شود." to "This product is not fresh produce; respiration load is not applied.", "تنفس خودکار = صفر؛ دمای اتاق در نقطهٔ انجماد یا پایین‌تر است (فرض مدل)." to "Auto respiration = zero because room temperature is at or below the product freezing point (model assumption).", "برای این دمای زیر صفر، دادهٔ تنفس قابل اتکا پیدا نشد؛ نرخ را بررسی یا دستی وارد کنید." to "No reliable respiration data was found for this sub-zero temperature. Check or enter a rate manually.",
        "ظرفیت گرمایی بالای نقطه انجماد برای این محصول ثبت نشده است." to "Cp above freezing is missing for this product.", "ظرفیت گرمایی زیر نقطه انجماد ثبت نشده است." to "Cp below freezing is missing for this product.", "گرمای نهان انجماد محصول ثبت نشده است." to "Product latent heat is missing.", "نقطه انجماد محصول موجود نیست؛ دمای نهایی زیر صفر قابل محاسبه نیست." to "The product freezing point is missing; a below-zero final temperature cannot be calculated.", "موجودی، ورودی روزانه یا نرخ تنفس نمی‌تواند منفی باشد." to "Inventory, daily intake, and respiration rate cannot be negative.", "ابعاد، ساعات کار یا زمان پایین‌آوری را بررسی کنید." to "Check dimensions, operating hours, and pull-down time.",
        "توجه: نرخ تنفس این محصول یا دما نیاز به بررسی دارد. توضیح نرخ را در بخش محصول بخوانید." to "Attention: check the respiration rate or temperature. See the product section for details.", "انتخاب‌های کندانسور و اواپراتور مقدماتی‌اند: کندانسور یک‌به‌یک با کمپرسور و اواپراتور بر اساس ظرفیت اسمی حالت انتخاب شده است. شرایط واقعی و کاتالوگ سازنده را پیش از خرید کنترل کنید." to "Condenser and evaporator selections are preliminary. Condensers are paired one-to-one with compressors; evaporators use the selected mode's nominal rating. Verify actual conditions and manufacturer data before purchase."
    )
    private val labels = mapOf(
        "length" to "طول اتاق (m)", "width" to "عرض اتاق (m)", "height" to "ارتفاع اتاق (m)",
        "inside" to "دمای اتاق (°C)", "outside" to "دمای محیط (°C)", "ground" to "دمای مرجع کف (°C)",
        "inventory" to "موجودی محصول (kg)", "mass" to "ورودی روزانه (kg/day)",
        "entry" to "دمای ورودی محصول (°C)", "final" to "دمای نهایی محصول (°C)",
        "pull" to "زمان پایین‌آوری محصول (h)", "cpA" to "Cp بالای انجماد (kJ/kg.K)",
        "cpB" to "Cp زیر انجماد (kJ/kg.K)", "freeze" to "نقطه انجماد (°C)",
        "latent" to "گرمای نهان (kJ/kg)", "latentFrac" to "درصد گرمای نهان (%)", "hours" to "کارکرد کمپرسور (h/day)",
        "uwall" to "U دیوار (W/m².K)", "uroof" to "U سقف (W/m².K)", "ufloor" to "U کف (W/m².K)",
        "ach" to "تعویض هوا ACH (per day)", "rhout" to "رطوبت نسبی بیرون (%)", "rhin" to "رطوبت نسبی داخل (%)",
        "density" to "چگالی هوا (kg/m³)", "lightW" to "روشنایی (W/m²)", "lightH" to "ساعت روشنایی (h/day)",
        "people" to "تعداد افراد", "peopleW" to "بار هر نفر (W)", "peopleH" to "حضور افراد (h/day)",
        "fanW" to "توان فن‌ها (W)", "fanH" to "کارکرد فن‌ها (h/day)", "defrost" to "دیفراست (kWh/day)",
        "safety" to "ضریب اطمینان (%)", "resp" to "تنفس محصول (mW/kg)"
    )
    private val defaults = linkedMapOf(
        "length" to "12", "width" to "8", "height" to "4", "inside" to "0", "outside" to "35", "ground" to "25",
        "inventory" to "96000", "mass" to "1000", "entry" to "10", "final" to "-18", "pull" to "18", "cpA" to "", "cpB" to "", "freeze" to "", "latent" to "", "latentFrac" to "100", "hours" to "18",
        "uwall" to "0.22", "uroof" to "0.22", "ufloor" to "0.25", "ach" to "2", "rhout" to "60", "rhin" to "85",
        "density" to "1.2", "lightW" to "8", "lightH" to "8", "people" to "2", "peopleW" to "300", "peopleH" to "8",
        "fanW" to "500", "fanH" to "24", "defrost" to "5", "safety" to "10", "resp" to "0"
    )
    private lateinit var root: LinearLayout
    private lateinit var productButton: Button
    private lateinit var modeSpinner: Spinner
    private lateinit var refrigerantSpinner: Spinner
    private lateinit var autoButton: Button
    private lateinit var manualButton: Button
    private lateinit var productInfo: TextView
    private lateinit var respirationInfo: TextView
    private lateinit var resultBox: LinearLayout
    private lateinit var statusText: TextView
    private var autoMode = false
    private var selectedProduct = 0
    private var updatingAuto = false
    private var updatingRespiration = false
    private var manualRespiration = false
    private var products: List<Product> = emptyList()
    private var productCategories: List<ProductCategory> = emptyList()
    private var respirationRecords: List<RespRecord> = emptyList()
    private var condenserCatalog: List<CondenserModel> = emptyList()
    private var evaporatorCatalog: List<EvaporatorModel> = emptyList()
    private val curves = mutableMapOf<String, List<Point>>()
    private val groups = mutableMapOf<String, Map<String, List<String>>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("cptash_settings", MODE_PRIVATE)
        isEnglish = prefs.getBoolean("english", false)
        selectedModePosition = prefs.getInt("mode", 0).coerceIn(0, 2)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        loadData()
        buildScreen()
        updateAutoValues()
        selectProduct(0)
    }

    private fun loadData() {
        val productJson = JSONArray(assets.open("products.json").bufferedReader().use { it.readText() })
        products = (0 until productJson.length()).map { i ->
            val o = productJson.getJSONObject(i)
            fun opt(key: String) = if (o.isNull(key)) null else o.optDouble(key).takeIf { it.isFinite() }
            Product(o.optInt("id"), o.optString("nameFa"), o.optString("name"), o.optString("group"), opt("tf"), opt("cpA"), opt("cpB"), opt("latent"))
        }
        val categoryJson = JSONObject(assets.open("product_categories.json").bufferedReader().use { it.readText() })
        val categoryArray = categoryJson.getJSONArray("categories")
        productCategories = (0 until categoryArray.length()).map { i ->
            val o = categoryArray.getJSONObject(i)
            ProductCategory(o.optString("key"), o.optString("labelFa"))
        }
        val respJson = JSONArray(assets.open("respiration.json").bufferedReader().use { it.readText() })
        respirationRecords = (0 until respJson.length()).map { i ->
            val o = respJson.getJSONObject(i)
            val temps = o.getJSONArray("temps")
            RespRecord(o.optString("group"), o.optString("name"), (0 until temps.length()).map { temps.optString(it) })
        }
        val accessoryJson = JSONObject(assets.open("equipment_r22.json").bufferedReader().use { it.readText() })
        val condenserArray = accessoryJson.getJSONArray("condensers")
        condenserCatalog = (0 until condenserArray.length()).map { i ->
            val o = condenserArray.getJSONObject(i)
            val dt = o.getJSONObject("dt")
            val ratings = mutableMapOf<String, Double>()
            val keys = dt.keys()
            while (keys.hasNext()) { val key = keys.next(); ratings[key] = dt.optDouble(key) }
            CondenserModel(o.optString("model"), ratings)
        }
        val evaporatorArray = accessoryJson.getJSONArray("evaporators")
        evaporatorCatalog = (0 until evaporatorArray.length()).map { i ->
            val o = evaporatorArray.getJSONObject(i)
            EvaporatorModel(o.optString("model"), o.optDouble("sc1"), o.optDouble("sc2"), o.optDouble("sc3"))
        }
        val equipment = JSONObject(assets.open("equipment_v16.json").bufferedReader().use { it.readText() })
        for (gas in listOf("R22", "R404A")) {
            val g = equipment.getJSONObject(gas)
            val modeMap = mutableMapOf<String, List<String>>()
            val gobj = g.getJSONObject("groups")
            for (mode in listOf("CHILLER", "FREEZER", "BLAST FREEZER")) {
                val a = gobj.getJSONObject(mode).getJSONArray("models")
                modeMap[mode] = (0 until a.length()).map { a.getJSONObject(it).getString("model") }
            }
            groups[gas] = modeMap
            val pa = g.getJSONArray("points")
            val list = ArrayList<Point>(pa.length())
            for (i in 0 until pa.length()) {
                val p = pa.getJSONObject(i)
                list.add(Point(p.getString("model"), p.getDouble("sst"), p.getDouble("sdt"), p.getDouble("capacity"), p.getDouble("power")))
            }
            curves[gas] = list
        }
    }

    private fun buildScreen() {
        val scroll = ScrollView(this).apply { setBackgroundColor(bg); clipToPadding = true; setPadding(dp(16), dp(14), dp(16), dp(28)) }
        screen = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutDirection = layoutDir }
        scroll.addView(screen)
        setContentView(scroll)
        if (Build.VERSION.SDK_INT >= 35) {
            scroll.setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                view.setPadding(dp(16), bars.top + dp(14), dp(16), bars.bottom + dp(28))
                insets
            }
            scroll.requestApplyInsets()
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutDirection = layoutDir }
        screen.addView(header, lp())
        val topRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; layoutDirection = layoutDir }
        header.addView(topRow, lp(bottom = 5))
        val brand = ImageView(this).apply {
            setImageResource(R.drawable.cpt_ash_logo)
            contentDescription = "CPT.ASH"
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        topRow.addView(brand, LinearLayout.LayoutParams(dp(190), dp(66)).apply { weight = 1f })
        languageSpinner = spinner(listOf("FA", "EN"))
        languageSpinner.setSelection(if (isEnglish) 1 else 0)
        topRow.addView(languageSpinner, LinearLayout.LayoutParams(dp(74), dp(46)))
        languageSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) {}
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val nextEnglish = position == 1
                if (nextEnglish != isEnglish && !restoringUi) {
                    getSharedPreferences("cptash_settings", MODE_PRIVATE).edit().putBoolean("english", nextEnglish).apply()
                    switchLanguage(nextEnglish)
                }
            }
        }
        addText(header, "محاسبه بار برودتی", 26f, white, true, bottom = 3)
        addText(header, "نسخه موبایل 0.7.0  •  محاسبات آفلاین", 13f, muted, bottom = 9)
        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = layoutDir }
        header.addView(nav, lp(bottom = 10))
        val calculationTab = Button(this).apply { text = tr("محاسبه بار", "Calculation"); isAllCaps = false; setOnClickListener { showCalculationPage() } }
        val cycleTab = Button(this).apply { text = tr("سیکل تبرید", "Refrigeration cycle"); isAllCaps = false; setOnClickListener { showCyclePage() } }
        val roomTab = Button(this).apply { text = tr("نمای سالن", "Room view"); isAllCaps = false; setOnClickListener { showRoomPage() } }
        nav.addView(calculationTab, LinearLayout.LayoutParams(0, dp(45), 1f).apply { marginEnd = dp(4) })
        nav.addView(cycleTab, LinearLayout.LayoutParams(0, dp(45), 1f).apply { marginStart = dp(4); marginEnd = dp(4) })
        nav.addView(roomTab, LinearLayout.LayoutParams(0, dp(45), 1f).apply { marginStart = dp(4) })

        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutDirection = layoutDir }
        screen.addView(root, lp())
        root.isFocusableInTouchMode = true
        root.requestFocus()
        fields.clear()

        val modeCard = card()
        root.addView(modeCard, lp(bottom = 12))
        addLabel(modeCard, "نوع پروژه")
        modeSpinner = spinner(listOf(textOf("CHILLER  |  بالای صفر"), textOf("FREEZER  |  زیر صفر"), textOf("BLAST FREEZER  |  تونل انجماد")))
        modeCard.addView(modeSpinner, lp(top = 5, bottom = 12))
        addLabel(modeCard, "مبرد")
        refrigerantSpinner = spinner(listOf("R22", "R404A", textOf("R507 (داده R22)")))
        modeCard.addView(refrigerantSpinner, lp(top = 5))
        modeSpinner.setSelection(selectedModePosition)

        section("مشخصات سردخانه", "ابعاد و دماهای طراحی")
        fieldGrid(listOf("length", "width", "height", "inside", "outside", "ground"))
        modeSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) {}
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (position == selectedModePosition) return
                selectedModePosition = position
                getSharedPreferences("cptash_settings", MODE_PRIVATE).edit().putInt("mode", position).apply()
                val defaultRoomTemp = listOf(0.0, -18.0, -25.0).getOrElse(position) { 0.0 }
                put("inside", defaultRoomTemp)
                if (!manualRespiration) updateRespirationRate()
            }
        }
        section("محصول و بار ورودی", "اطلاعات محصول برای بار پایین‌آوری")
        val productCard = card(); root.addView(productCard, lp(bottom = 8))
        productButton = Button(this).apply { isAllCaps = false; textSize = 14f; setTextColor(white); background = shape(panel2, 14); gravity = (if (isEnglish) Gravity.LEFT else Gravity.RIGHT) or Gravity.CENTER_VERTICAL; setPadding(16, 12, 16, 12); setOnClickListener { showProductPicker() } }
        productCard.addView(productButton, lp(bottom = 7))
        productInfo = addText(productCard, "", 12f, muted, bottom = 5)
        val modeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        productCard.addView(modeRow, lp(bottom = 8))
        manualButton = Button(this).apply { text = textOf("ورودی دستی"); isAllCaps = false; setOnClickListener { autoMode = false; updateModeButtons() } }
        autoButton = Button(this).apply { text = textOf("AUTO برآوردی"); isAllCaps = false; setOnClickListener { autoMode = true; updateModeButtons(); updateAutoValues() } }
        modeRow.addView(manualButton, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(5) })
        modeRow.addView(autoButton, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(5) })
        addText(productCard, "AUTO: موجودی اولیه = حجم اتاق ÷ ۴ تن؛ ورودی روزانه = ۱۰٪ این برآورد. موجودی و مقدار روزانه قابل ویرایش‌اند.", 11.5f, orange, bottom = 8)
        fieldGridInto(productCard, listOf("inventory", "mass", "entry", "final", "pull", "resp", "cpA", "cpB", "freeze", "latent", "latentFrac"))
        val respRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; layoutDirection = layoutDir }
        productCard.addView(respRow, lp(top = 8))
        respirationInfo = TextView(this).apply { textSize = 11.5f; setTextColor(muted); gravity = if (isEnglish) Gravity.LEFT else Gravity.RIGHT; textDirection = if (isEnglish) View.TEXT_DIRECTION_LTR else View.TEXT_DIRECTION_RTL }
        respRow.addView(respirationInfo, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(7) })
        val respAuto = Button(this).apply {
            text = textOf("نرخ تنفس خودکار"); isAllCaps = false; textSize = 11f; setTextColor(white); background = shape(panel2, 11)
            setOnClickListener { manualRespiration = false; updateRespirationRate() }
        }
        respRow.addView(respAuto, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(42)))

        section("پارامترهای محاسبه", "مقادیر اولیه مطابق نسخه دسکتاپ؛ در صورت نیاز ویرایش کنید")
        fieldGrid(listOf("hours", "safety", "uwall", "uroof", "ufloor", "ach", "rhout", "rhin", "density", "lightW", "lightH", "people", "peopleW", "peopleH", "fanW", "fanH", "defrost"))

        val calc = Button(this).apply {
            text = textOf("محاسبه بار و پیشنهاد کمپرسور"); isAllCaps = false; textSize = 16f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(4, 28, 38)); background = shape(mint, 16); setOnClickListener { calculate() }
        }
        root.addView(calc, lp(top = 12, bottom = 14).apply { height = dp(56) })
        statusText = addText(root, "", 12f, muted, bottom = 10)
        resultBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutDirection = layoutDir }
        root.addView(resultBox)
        cycleRoot = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutDirection = layoutDir; visibility = View.GONE }
        screen.addView(cycleRoot, lp())
        buildCyclePage()
        roomRoot = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutDirection = layoutDir; visibility = View.GONE }
        screen.addView(roomRoot, lp())
        buildRoomPage()
        updateModeButtons()
        if (products.isNotEmpty()) refreshSelectedProductDisplay()
    }

    private fun switchLanguage(english: Boolean) {
        val saved = fields.mapValues { it.value.text.toString() }
        val hadResults = ::resultBox.isInitialized && resultBox.childCount > 0
        val productIndex = selectedProduct
        val wasManualResp = manualRespiration
        val wasAuto = autoMode
        val wasInventoryEdited = inventoryEdited
        val refrigerant = if (::refrigerantSpinner.isInitialized) refrigerantSpinner.selectedItemPosition else 0
        val showCycle = ::cycleRoot.isInitialized && cycleRoot.visibility == View.VISIBLE
        val showRoom = ::roomRoot.isInitialized && roomRoot.visibility == View.VISIBLE
        restoringUi = true
        isEnglish = english
        buildScreen()
        selectedProduct = productIndex.coerceIn(0, (products.size - 1).coerceAtLeast(0))
        autoMode = wasAuto
        manualRespiration = wasManualResp
        inventoryEdited = wasInventoryEdited
        modeSpinner.setSelection(selectedModePosition)
        refrigerantSpinner.setSelection(refrigerant.coerceIn(0, 2))
        saved.forEach { (key, value) -> fields[key]?.setText(value) }
        refreshSelectedProductDisplay()
        updateModeButtons()
        if (!manualRespiration) updateRespirationRate()
        restoringUi = false
        if (hadResults) calculate()
        if (showCycle) showCyclePage() else if (showRoom) showRoomPage() else showCalculationPage()
    }

    private fun showCalculationPage() {
        if (::root.isInitialized) root.visibility = View.VISIBLE
        if (::cycleRoot.isInitialized) cycleRoot.visibility = View.GONE
        if (::roomRoot.isInitialized) roomRoot.visibility = View.GONE
    }

    private fun showCyclePage() {
        if (::root.isInitialized) root.visibility = View.GONE
        if (::roomRoot.isInitialized) roomRoot.visibility = View.GONE
        if (::cycleRoot.isInitialized) {
            // Recalculate on entry so the cycle point and equipment match current inputs.
            calculate()
            // Rebuild summary chips from current inputs; the drawing itself reads live values.
            buildCyclePage()
            cycleRoot.visibility = View.VISIBLE
            cycleDiagram.invalidate()
        }
    }

    private fun showRoomPage() {
        if (::root.isInitialized) root.visibility = View.GONE
        if (::cycleRoot.isInitialized) cycleRoot.visibility = View.GONE
        if (::roomRoot.isInitialized) {
            buildRoomPage()
            roomRoot.visibility = View.VISIBLE
        }
    }

    private var lastPicks: List<Pick> = emptyList()
    private var lastTe = Double.NaN
    private var lastTc = Double.NaN
    private var cycleCompressorModel = ""
    private var cycleCondenserModel = ""
    private var cycleEvaporatorModel = ""

    private fun buildCyclePage() {
        cycleRoot.removeAllViews()
        addText(cycleRoot, tr("سیکل تبرید", "Refrigeration cycle"), 22f, white, true, bottom = 3)
        addText(cycleRoot, tr("مسیر جریان مبرد و تجهیزات اصلی", "Refrigerant flow and main components"), 13f, muted, bottom = 10)
        val summary = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = layoutDir }
        cycleRoot.addView(summary, lp(bottom = 10))
        val room = num("inside")
        val ambient = num("outside")
        val gas = if (::refrigerantSpinner.isInitialized) refrigerantSpinner.selectedItem?.toString()?.substringBefore(" ") ?: "R22" else "R22"
        val condensing = if (lastTc.isFinite()) lastTc else ambient + 10.0
        val evaporating = if (lastTe.isFinite()) lastTe else room - 8.0
        val chips = listOf(
            tr("تقطیر", "Condensing") to formatTemp(condensing),
            tr("مبرد / دمای اتاق", "Refrigerant / room temperature") to "$gas  •  ${formatTemp(room)}",
            tr("تبخیر", "Evaporating") to formatTemp(evaporating)
        )
        chips.forEachIndexed { index, (label, value) ->
            val color = when (index) { 0 -> Color.rgb(255, 116, 128); 1 -> mint; else -> Color.rgb(80, 207, 255) }
            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutDirection = View.LAYOUT_DIRECTION_LTR
                background = shape(panel2, 12)
                setPadding(dp(5), dp(8), dp(5), dp(8))
                addView(TextView(this@MainActivity).apply {
                    text = label; textSize = 10f; setTextColor(muted); gravity = Gravity.CENTER
                    maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                addView(TextView(this@MainActivity).apply {
                    text = value; textSize = 13f; setTextColor(color); gravity = Gravity.CENTER
                    maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
                    textDirection = View.TEXT_DIRECTION_LTR
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(3) })
            }
            summary.addView(tile, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (index < 2) marginEnd = dp(5) })
        }
        cycleDiagram = CycleDiagramView()
        cycleRoot.addView(cycleDiagram, lp(bottom = 10))
        addText(cycleRoot, tr("دمای تبخیر = دمای اتاق − ۸ K  •  دمای تقطیر = دمای محیط + ۱۰ K (فرض اولیه)", "Evaporating temperature = room − 8 K  •  condensing temperature = ambient + 10 K (initial assumption)"), 12f, orange, bottom = 9)
        val legend = card(); cycleRoot.addView(legend, lp(bottom = 9))
        addText(legend, tr("راهنمای رنگ لوله‌ها", "Pipe color legend"), 14f, white, true, bottom = 5)
        addText(legend, tr("قرمز: گاز داغِ دهش   •   زرد: مایع پرفشار   •   آبی: بخار کم‌فشارِ مکش", "Red: hot discharge gas   •   Amber: high-pressure liquid   •   Blue: low-pressure suction vapor"), 12f, muted)
        val components = card(); cycleRoot.addView(components, lp(bottom = 12))
        addText(components, tr("مسیر سیکل", "Cycle sequence"), 14f, white, true, bottom = 5)
        addText(components, tr("کمپرسور ← کندانسور ← رسیور ← فیلتر درایر ← شیر برقی ← سایت‌گلاس ← TXV ← اواپراتور ← آکومولاتور مکش ← کمپرسور", "Compressor → condenser → receiver → filter drier → solenoid valve → sight glass → TXV → evaporator → suction accumulator → compressor"), 12f, muted)
        cycleDiagram.invalidate()
    }

    private fun cycleDiagramIfReady() {
        if (::cycleDiagram.isInitialized) cycleDiagram.invalidate()
    }

    private fun updateCycleEquipmentLabels(picks: List<Pick>) {
        val first = picks.firstOrNull()
        cycleCompressorModel = first?.let { "${it.model} ×${it.units}" } ?: tr("پس از محاسبه", "After calculation")
        cycleCondenserModel = first?.let { pick ->
            condenserSuggestions(pick).firstOrNull()?.let { "${it.model} ×${it.units}" }
        } ?: tr("پس از محاسبه", "After calculation")
        cycleEvaporatorModel = first?.let { pick ->
            evaporatorSuggestions(pick.q, selectedModePosition).firstOrNull()?.let { "${it.model} ×${it.units}" }
        } ?: tr("پس از محاسبه", "After calculation")
        cycleDiagramIfReady()
    }

    private fun formatTemp(value: Double): String = if (value.isFinite()) "${if (value > 0) "+" else ""}${"%.1f".format(java.util.Locale.US, value)}°C" else "—"

    private inner class CycleDiagramView : View(this@MainActivity) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val red = Color.rgb(255, 75, 88)
        private val amber = Color.rgb(255, 174, 54)
        private val blue = Color.rgb(45, 164, 255)
        private val cyan = Color.rgb(25, 218, 228)
        private val design = RectF(0f, 0f, 1000f, 1120f)
        private val discharge = listOf(210f to 170f, 330f to 170f)
        private val liquidInlet = listOf(555f to 170f, 690f to 170f, 690f to 145f, 759f to 145f)
        private val receiverOutlet = listOf(821f to 172f, 850f to 172f, 850f to 280f, 900f to 280f)
        private val liquidRail = listOf(900f to 280f, 900f to 650f, 810f to 650f)
        private val txvOutlet = listOf(695f to 650f, 650f to 650f, 650f to 480f, 540f to 480f)
        private val evapOutlet = listOf(350f to 480f, 260f to 480f, 260f to 830f, 158f to 830f)
        private val suction = listOf(107f to 855f, 45f to 855f, 45f to 170f, 65f to 170f)

        init { setBackgroundColor(bg); contentDescription = tr("نمودار متحرک سیکل تبرید", "Animated refrigeration cycle diagram") }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val measuredWidth = View.MeasureSpec.getSize(widthMeasureSpec)
            val desiredHeight = (measuredWidth * 1.12f).toInt()
            val measuredHeight = View.resolveSize(desiredHeight, heightMeasureSpec)
            setMeasuredDimension(measuredWidth, measuredHeight)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val save = canvas.save()
            val scale = min(width / 1000f, height / 1120f)
            canvas.translate((width - 1000f * scale) / 2f, (height - 1120f * scale) / 2f)
            canvas.scale(scale, scale)
            val now = SystemClock.uptimeMillis()
            drawBackdrop(canvas)
            drawRoom(canvas)

            // Piping follows the actual cycle. Liquid leaves the TXV leftward, rises, then turns left into the evaporator.
            pipe(canvas, discharge, red)
            pipe(canvas, liquidInlet, amber); pipe(canvas, receiverOutlet, amber); pipe(canvas, liquidRail, amber)
            pipe(canvas, txvOutlet, blue); pipe(canvas, evapOutlet, blue); pipe(canvas, suction, blue)
            arrow(canvas, 280f, 170f, 1f, 0f, red)
            arrow(canvas, 640f, 170f, 1f, 0f, amber); arrow(canvas, 690f, 157f, 0f, -1f, amber); arrow(canvas, 735f, 145f, 1f, 0f, amber)
            arrow(canvas, 835f, 172f, 1f, 0f, amber); arrow(canvas, 850f, 225f, 0f, 1f, amber); arrow(canvas, 900f, 455f, 0f, 1f, amber); arrow(canvas, 855f, 650f, -1f, 0f, amber)
            arrow(canvas, 672f, 650f, -1f, 0f, blue); arrow(canvas, 650f, 570f, 0f, -1f, blue); arrow(canvas, 575f, 480f, -1f, 0f, blue)
            arrow(canvas, 295f, 480f, -1f, 0f, blue); arrow(canvas, 260f, 700f, 0f, 1f, blue); arrow(canvas, 205f, 830f, -1f, 0f, blue)
            arrow(canvas, 75f, 855f, -1f, 0f, blue); arrow(canvas, 45f, 500f, 0f, -1f, blue); arrow(canvas, 54f, 170f, 1f, 0f, blue)

            drawFlow(canvas, discharge, red, now, 0.00017f, 2)
            drawFlow(canvas, liquidInlet, amber, now, 0.00014f, 2)
            drawFlow(canvas, receiverOutlet + liquidRail.drop(1), amber, now, 0.00014f, 3)
            drawFlow(canvas, txvOutlet, blue, now, 0.00014f, 2)
            drawFlow(canvas, evapOutlet, blue, now, 0.00014f, 2)
            drawFlow(canvas, suction, blue, now, 0.00015f, 3)

            drawCompressor(canvas, now)
            drawCondenser(canvas, 330f, 95f, 225f, 150f, now)
            drawReceiver(canvas, 720f, 80f, 140f, 150f, amber, tr("رسیور مایع", "Liquid receiver"), "")
            drawInline(canvas, 900f, 355f, tr("فیلتر درایر", "Filter drier"), 0)
            drawInline(canvas, 900f, 455f, tr("شیر برقی", "Solenoid valve"), 1)
            drawInline(canvas, 900f, 555f, tr("سایت‌گلاس", "Sight glass"), 2)
            drawTxv(canvas, 690f, 600f, 125f, 100f)
            drawEvaporator(canvas, 350f, 430f, 190f, 100f, now)
            drawReceiver(canvas, 75f, 800f, 115f, 120f, blue, tr("آکومولاتور مکش", "Suction accumulator"), "")
            drawLabel(canvas, 500f, 1060f, tr("ذرات متحرک، جهت جریان مبرد را نشان می‌دهند", "Moving particles show refrigerant flow direction"), 37f, muted, false)
            canvas.restoreToCount(save)
            if (isShown) postInvalidateDelayed(40L)
        }

        private fun drawBackdrop(canvas: Canvas) {
            paint.shader = LinearGradient(0f, 0f, 1000f, 1120f, intArrayOf(Color.rgb(4, 18, 30), Color.rgb(8, 39, 57), Color.rgb(4, 20, 33)), null, Shader.TileMode.CLAMP)
            canvas.drawRoundRect(design, 34f, 34f, paint); paint.shader = null
            paint.shader = android.graphics.RadialGradient(500f, 565f, 470f, intArrayOf(Color.argb(48, 29, 180, 196), Color.argb(10, 15, 99, 130), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
            canvas.drawRoundRect(RectF(10f, 10f, 990f, 1110f), 30f, 30f, paint); paint.shader = null
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 2f; paint.color = Color.argb(110, 31, 154, 183)
            canvas.drawRoundRect(RectF(6f, 6f, 994f, 1114f), 30f, 30f, paint); paint.style = Paint.Style.FILL
            // soft ambient glows
            paint.color = Color.argb(12, 23, 205, 222); canvas.drawCircle(480f, 490f, 240f, paint)
        }

        private fun drawRoom(canvas: Canvas) {
            paint.shader = LinearGradient(285f, 430f, 710f, 780f, Color.rgb(24, 71, 91), Color.rgb(10, 39, 57), Shader.TileMode.CLAMP)
            canvas.drawRoundRect(RectF(285f, 430f, 710f, 780f), 28f, 28f, paint); paint.shader = null
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 5f; paint.color = Color.rgb(56, 139, 163)
            canvas.drawRoundRect(RectF(285f, 430f, 710f, 780f), 28f, 28f, paint)
            // floor perspective and insulated wall seams
            paint.strokeWidth = 2f; paint.color = Color.argb(85, 117, 184, 197)
            canvas.drawLine(300f, 710f, 695f, 710f, paint); canvas.drawLine(305f, 455f, 305f, 690f, paint)
            canvas.drawLine(690f, 455f, 690f, 690f, paint); canvas.drawLine(305f, 710f, 360f, 765f, paint); canvas.drawLine(690f, 710f, 640f, 765f, paint)
            paint.style = Paint.Style.FILL
            // product pallets
            for (i in 0..2) {
                val x = 340f + i * 58f
                paint.color = Color.rgb(139, 163, 165); canvas.drawRoundRect(RectF(x, 650f, x + 47f, 680f), 4f, 4f, paint)
                paint.color = Color.rgb(78, 112, 121); canvas.drawRect(x + 4f, 655f, x + 43f, 659f, paint); canvas.drawRect(x + 4f, 666f, x + 43f, 670f, paint)
                paint.color = Color.rgb(148, 105, 61); canvas.drawRect(x - 2f, 683f, x + 49f, 691f, paint)
            }
            drawLabel(canvas, 495f, 588f, tr("سردخانه", "Cold room"), 41f, white, true)
            drawLabel(canvas, 495f, 625f, "T = ${formatTemp(num("inside"))}", 35f, mint, true)
        }

        private fun pipe(canvas: Canvas, points: List<Pair<Float, Float>>, color: Int) {
            val path = path(points)
            paint.style = Paint.Style.STROKE; paint.strokeCap = Paint.Cap.ROUND; paint.strokeJoin = Paint.Join.ROUND
            paint.color = Color.argb(150, 0, 4, 12); paint.strokeWidth = 32f; canvas.drawPath(path, paint)
            paint.color = Color.rgb(15, 27, 38); paint.strokeWidth = 24f; canvas.drawPath(path, paint)
            paint.color = darken(color, .48f); paint.strokeWidth = 19f; canvas.drawPath(path, paint)
            paint.color = color; paint.strokeWidth = 13f; canvas.drawPath(path, paint)
            paint.color = Color.argb(165, 255, 255, 255); paint.strokeWidth = 2.8f; canvas.drawPath(path, paint)
            // Polished metal unions at each elbow make the pipe route easier to read.
            points.drop(1).dropLast(1).forEach { (x, y) ->
                paint.style = Paint.Style.FILL; paint.color = Color.rgb(20, 35, 47); canvas.drawCircle(x, y, 10f, paint)
                paint.color = color; canvas.drawCircle(x, y, 6.5f, paint)
                paint.color = Color.argb(175, 255, 255, 255); canvas.drawCircle(x - 2f, y - 2f, 1.8f, paint)
            }
            paint.style = Paint.Style.FILL
        }

        private fun darken(color: Int, factor: Float): Int = Color.rgb((Color.red(color) * factor).toInt(), (Color.green(color) * factor).toInt(), (Color.blue(color) * factor).toInt())

        private fun path(points: List<Pair<Float, Float>>) = Path().apply { moveTo(points.first().first, points.first().second); points.drop(1).forEach { lineTo(it.first, it.second) } }

        private fun drawFlow(canvas: Canvas, points: List<Pair<Float, Float>>, color: Int, now: Long, speed: Float, count: Int) {
            val lengths = points.zipWithNext().map { (a, b) -> kotlin.math.hypot((b.first-a.first).toDouble(), (b.second-a.second).toDouble()).toFloat() }
            val total = lengths.sum().coerceAtLeast(1f)
            val phase = (now * speed) % 1f
            for (i in 0 until count) {
                var distance = ((phase + i.toFloat() / count) % 1f) * total
                var index = 0
                while (index < lengths.lastIndex && distance > lengths[index]) { distance -= lengths[index]; index++ }
                val a = points[index]; val b = points[index + 1]; val t = (distance / lengths[index].coerceAtLeast(1f)).coerceIn(0f, 1f)
                val x = a.first + (b.first - a.first) * t; val y = a.second + (b.second - a.second) * t
                paint.color = Color.argb(50, Color.red(color), Color.green(color), Color.blue(color)); canvas.drawCircle(x, y, 9f, paint)
                paint.color = Color.WHITE; canvas.drawCircle(x, y, 4.5f, paint)
                paint.color = color; canvas.drawCircle(x, y, 2.6f, paint)
            }
        }

        private fun drawCompressor(canvas: Canvas, now: Long) {
            // Layered enamel shell, machined head, feet and service fittings.
            paint.color = Color.argb(90, 0, 0, 0); canvas.drawRoundRect(RectF(48f, 218f, 232f, 235f), 9f, 9f, paint)
            panel(canvas, RectF(55f, 115f, 225f, 225f), cyan)
            paint.shader = LinearGradient(70f, 125f, 206f, 213f, intArrayOf(Color.rgb(17, 74, 72), Color.rgb(30, 151, 123), Color.rgb(11, 64, 69)), null, Shader.TileMode.CLAMP)
            canvas.drawRoundRect(RectF(68f, 130f, 207f, 207f), 23f, 23f, paint); paint.shader = null
            paint.shader = LinearGradient(86f, 126f, 190f, 199f, Color.rgb(51, 178, 143), Color.rgb(18, 91, 87), Shader.TileMode.CLAMP)
            canvas.drawRoundRect(RectF(86f, 125f, 190f, 198f), 18f, 18f, paint); paint.shader = null
            paint.color = Color.rgb(12, 50, 59); canvas.drawRoundRect(RectF(108f, 139f, 166f, 182f), 11f, 11f, paint)
            paint.color = Color.rgb(111, 199, 173); canvas.drawCircle(137f, 160f, 12f, paint)
            paint.color = Color.rgb(18, 82, 77); canvas.drawCircle(137f, 160f, 7f, paint)
            // cooling ribs and terminal cover
            paint.color = Color.argb(100, 208, 245, 229)
            for (i in 0..5) canvas.drawLine(92f + i * 4f, 188f, 92f + i * 4f, 197f, paint)
            val terminal = RectF(174f, 143f, 202f, 170f)
            paint.shader = LinearGradient(terminal.left, terminal.top, terminal.right, terminal.bottom, Color.rgb(95, 119, 122), Color.rgb(35, 61, 69), Shader.TileMode.CLAMP)
            canvas.drawRoundRect(terminal, 6f, 6f, paint); paint.shader = null
            paint.color = Color.rgb(12, 57, 61); canvas.drawRoundRect(RectF(78f, 200f, 101f, 217f), 4f, 4f, paint); canvas.drawRoundRect(RectF(181f, 200f, 204f, 217f), 4f, 4f, paint)
            paint.strokeWidth = 9f; paint.color = cyan; canvas.drawLine(65f, 166f, 55f, 166f, paint); canvas.drawLine(218f, 166f, 230f, 166f, paint); paint.strokeWidth = 1f
            paint.color = Color.argb(190, 235, 255, 249); canvas.drawCircle(66f, 166f, 5f, paint); canvas.drawCircle(216f, 166f, 5f, paint)
            drawLabel(canvas, 140f, 240f, tr("کمپرسور", "Compressor"), 34f, white, true)
            drawModelChip(canvas, 140f, 248f, 198f, cycleCompressorModel.ifBlank { tr("پس از محاسبه", "After calculation") })
        }

        private fun drawCondenser(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, now: Long) {
            panel(canvas, RectF(x, y, x+w, y+h), red)
            val coil = RectF(x+14, y+16, x+w-14, y+94)
            paint.shader = LinearGradient(coil.left, coil.top, coil.right, coil.bottom, intArrayOf(Color.rgb(41, 58, 68), Color.rgb(111, 137, 147), Color.rgb(43, 62, 71)), null, Shader.TileMode.CLAMP)
            canvas.drawRoundRect(coil, 10f, 10f, paint); paint.shader = null
            // Dense coil fins with subtle copper return bends.
            paint.strokeWidth = 1.6f; paint.color = Color.argb(190, 193, 214, 216)
            for (i in 0..21) { val xx=x+20f+i*8.6f; canvas.drawLine(xx,y+23f,xx,y+87f,paint) }
            paint.strokeWidth = 2.2f; paint.color = Color.argb(180, 193, 122, 74)
            for (i in 0..5) { val yy=y+27f+i*11f; canvas.drawLine(x+19f,yy,x+w-19f,yy,paint) }
            paint.strokeWidth = 1f
            drawFan(canvas, x+71f, y+55f, 25f, now, 1f); drawFan(canvas, x+157f, y+55f, 25f, now, -1f)
            drawLabel(canvas, x+w/2f, y+117f, tr("کندانسور هوایی", "Air-cooled condenser"), 29f, white, true)
            drawModelChip(canvas, x+w/2f, y+125f, w-10f, cycleCondenserModel.ifBlank { tr("پس از محاسبه", "After calculation") })
        }

        private fun drawFan(canvas: Canvas, cx: Float, cy: Float, radius: Float, now: Long, direction: Float) {
            paint.color = Color.argb(110, 0, 0, 0); canvas.drawCircle(cx+2f, cy+3f, radius+5f, paint)
            paint.color = Color.rgb(16, 34, 45); canvas.drawCircle(cx, cy, radius+4f, paint)
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 2f; paint.color = Color.rgb(190, 208, 210); canvas.drawCircle(cx, cy, radius+1f, paint); paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(cx-radius, cy-radius, cx+radius, cy+radius, Color.rgb(128, 150, 158), Color.rgb(44, 66, 78), Shader.TileMode.CLAMP)
            canvas.drawCircle(cx, cy, radius, paint); paint.shader = null
            val rotation = (now % 2400L) / 2400f * 360f * direction
            val save = canvas.save(); canvas.rotate(rotation, cx, cy)
            paint.color = Color.rgb(197, 215, 216)
            repeat(5) { i ->
                canvas.save(); canvas.rotate(i*72f, cx, cy)
                val blade = Path().apply { moveTo(cx, cy-4f); cubicTo(cx+7f, cy-radius*.42f, cx+17f, cy-radius*.78f, cx+4f, cy-radius+5f); cubicTo(cx-4f, cy-radius*.55f, cx-4f, cy-radius*.24f, cx, cy-4f); close() }
                canvas.drawPath(blade, paint); canvas.restore()
            }
            paint.color = Color.rgb(55, 74, 84); canvas.drawCircle(cx, cy, 7f, paint); canvas.restoreToCount(save)
            paint.color = Color.argb(190, 235, 246, 246); canvas.drawCircle(cx-2f, cy-2f, 2.4f, paint)
        }

        private fun drawEvaporator(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, now: Long) {
            panel(canvas, RectF(x, y, x+w, y+h), blue)
            val coil = RectF(x+8f,y+12f,x+w-8f,y+69f)
            paint.shader = LinearGradient(coil.left, coil.top, coil.right, coil.bottom, intArrayOf(Color.rgb(50, 79, 91), Color.rgb(125, 157, 165), Color.rgb(51, 79, 93)), null, Shader.TileMode.CLAMP)
            canvas.drawRoundRect(coil,8f,8f,paint); paint.shader = null
            paint.strokeWidth=1.5f; paint.color=Color.rgb(177,211,219); for(i in 0..15) canvas.drawLine(x+12f+i*10.4f,y+17f,x+12f+i*10.4f,y+64f,paint)
            paint.strokeWidth=2f; paint.color=Color.argb(190, 108, 167, 193); canvas.drawLine(x+12f,y+34f,x+w-12f,y+34f,paint)
            paint.strokeWidth=1f; drawFan(canvas,x+62f,y+41f,22f,now,1f); drawFan(canvas,x+129f,y+41f,22f,now,-1f)
            drawLabel(canvas,x+w/2f,y+88f,tr("اواپراتور", "Evaporator"),27f,white,true)
            drawModelChip(canvas, x+w/2f, y+97f, w+2f, cycleEvaporatorModel.ifBlank { tr("پس از محاسبه", "After calculation") })
        }

        private fun drawReceiver(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, accent: Int, title: String, subtitle: String) {
            val body = RectF(x+w*.28f,y+12f,x+w*.72f,y+h*.68f)
            paint.shader=LinearGradient(body.left,body.top,body.right,body.bottom, intArrayOf(Color.rgb(24,107,96),Color.rgb(16,67,71),Color.rgb(26,131,112)),null,Shader.TileMode.CLAMP)
            canvas.drawRoundRect(body,w*.20f,w*.20f,paint); paint.shader=null
            paint.style=Paint.Style.STROKE; paint.strokeWidth=3f; paint.color=Color.rgb(113,200,178); canvas.drawRoundRect(body,w*.20f,w*.20f,paint); paint.style=Paint.Style.FILL
            paint.color=Color.rgb(152,190,183); canvas.drawRoundRect(RectF(body.centerX()-13f,body.centerY()-10f,body.centerX()+13f,body.centerY()+12f),4f,4f,paint)
            paint.color=accent; canvas.drawRect(body.centerX()-4f,y+2f,body.centerX()+4f,y+14f,paint)
            drawLabel(canvas,x+w/2f,y+h*.83f,title,if(w<120)25f else 30f,white,true)
            if (subtitle.isNotBlank()) drawLabel(canvas,x+w/2f,y+h*.97f,subtitle,20f,muted,false)
        }

        private fun drawInline(canvas: Canvas, centerX: Float, centerY: Float, title: String, kind: Int) {
            // Equipment is placed directly in series on the liquid line; labels sit in a separate aligned column.
            val label = RectF(718f, centerY-22f, 846f, centerY+22f)
            paint.color=Color.rgb(13,38,53); canvas.drawRoundRect(label,12f,12f,paint)
            paint.style=Paint.Style.STROKE; paint.strokeWidth=2f; paint.color=Color.argb(160,255,174,54); canvas.drawRoundRect(label,12f,12f,paint); paint.style=Paint.Style.FILL
            drawLabel(canvas,label.centerX(),centerY+7f,title,20f,white,true)

            val body=RectF(centerX-36f,centerY-29f,centerX+36f,centerY+29f)
            paint.shader=LinearGradient(body.left,body.top,body.right,body.bottom,Color.rgb(89,112,123),Color.rgb(24,49,62),Shader.TileMode.CLAMP)
            canvas.drawRoundRect(body,13f,13f,paint); paint.shader=null
            paint.style=Paint.Style.STROKE; paint.strokeWidth=2.5f; paint.color=amber; canvas.drawRoundRect(body,13f,13f,paint); paint.style=Paint.Style.FILL
            when(kind) {
                0 -> { // filter drier cartridge
                    paint.color=Color.rgb(190,205,202); canvas.drawRoundRect(RectF(centerX-20f,centerY-12f,centerX+20f,centerY+12f),8f,8f,paint)
                    paint.color=Color.rgb(92,124,132); canvas.drawRect(centerX-10f,centerY-10f,centerX+10f,centerY+10f,paint)
                    paint.color=amber; canvas.drawRect(centerX-29f,centerY-6f,centerX-20f,centerY+6f,paint); canvas.drawRect(centerX+20f,centerY-6f,centerX+29f,centerY+6f,paint)
                }
                1 -> { // solenoid coil and valve body
                    paint.color=Color.rgb(189,143,65); canvas.drawRoundRect(RectF(centerX-21f,centerY+4f,centerX+21f,centerY+19f),5f,5f,paint)
                    paint.color=Color.rgb(40,55,66); canvas.drawRoundRect(RectF(centerX-13f,centerY-22f,centerX+13f,centerY+5f),5f,5f,paint)
                    paint.style=Paint.Style.STROKE; paint.strokeWidth=2f; paint.color=Color.rgb(232,190,103)
                    for(i in 0..3) canvas.drawLine(centerX-10f+i*6f,centerY-18f,centerX-10f+i*6f,centerY+1f,paint)
                    paint.style=Paint.Style.FILL
                }
                else -> { // sight glass
                    paint.color=Color.rgb(192,147,66); canvas.drawCircle(centerX,centerY,19f,paint)
                    paint.color=Color.rgb(20,43,54); canvas.drawCircle(centerX,centerY,13f,paint)
                    paint.color=Color.rgb(82,225,172); canvas.drawCircle(centerX-4f,centerY-3f,5f,paint)
                    paint.color=Color.argb(130,255,255,255); canvas.drawCircle(centerX+5f,centerY+5f,2.5f,paint)
                }
            }
        }

        private fun drawModelChip(canvas: Canvas, centerX: Float, top: Float, width: Float, model: String) {
            val rect=RectF(centerX-width/2f,top,centerX+width/2f,top+30f)
            paint.color=Color.argb(225,7,24,36); canvas.drawRoundRect(rect,10f,10f,paint)
            paint.style=Paint.Style.STROKE; paint.strokeWidth=1.5f; paint.color=Color.argb(155,146,184,194); canvas.drawRoundRect(rect,10f,10f,paint); paint.style=Paint.Style.FILL
            paint.textSize=21f; paint.typeface=Typeface.DEFAULT; paint.textAlign=Paint.Align.CENTER
            var shown=model
            while (shown.length>4 && paint.measureText(shown)>width-16f) shown=shown.dropLast(2).trimEnd() + "…"
            drawLabel(canvas,centerX,top+22f,shown,21f,muted,false)
        }

        private fun drawTxv(canvas: Canvas, x: Float, y: Float, w: Float, h: Float) {
            // brass valve body, bonnet, sensing bulb and capillary
            paint.color=Color.rgb(135,91,37); canvas.drawRoundRect(RectF(x+5f,y+42f,x+w-5f,y+72f),12f,12f,paint)
            paint.shader=LinearGradient(x,y,x+w,y+h,Color.rgb(255,211,105),Color.rgb(158,94,35),Shader.TileMode.CLAMP)
            canvas.drawRoundRect(RectF(x+25f,y+46f,x+w-25f,y+68f),9f,9f,paint); paint.shader=null
            paint.color=Color.rgb(226,173,79); canvas.drawRoundRect(RectF(x+43f,y+19f,x+82f,y+54f),8f,8f,paint)
            paint.style=Paint.Style.STROKE; paint.strokeWidth=6f; paint.color=Color.rgb(206,111,63)
            val coil=Path().apply { moveTo(x+62f,y+19f); cubicTo(x+20f,y-7f,x+104f,y-4f,x+69f,y+12f); cubicTo(x+41f,y+23f,x+27f,y+6f,x+33f,y+12f) }; canvas.drawPath(coil,paint); paint.style=Paint.Style.FILL
            drawLabel(canvas,x+w/2f,y+90f,"TXV",27f,white,true)
        }

        private fun panel(canvas: Canvas, rect: RectF, accent: Int) {
            paint.color = Color.argb(105, 0, 0, 0)
            canvas.drawRoundRect(RectF(rect.left+7f,rect.top+9f,rect.right+7f,rect.bottom+10f),22f,22f,paint)
            paint.shader=LinearGradient(rect.left,rect.top,rect.right,rect.bottom,Color.rgb(50,84,101),Color.rgb(14,39,55),Shader.TileMode.CLAMP)
            canvas.drawRoundRect(rect,18f,18f,paint); paint.shader=null
            paint.style=Paint.Style.STROKE; paint.strokeWidth=1.5f; paint.color=Color.argb(110,235,249,250)
            canvas.drawRoundRect(RectF(rect.left+4f,rect.top+4f,rect.right-4f,rect.top+12f),12f,12f,paint)
            paint.style=Paint.Style.STROKE; paint.strokeWidth=3f; paint.color=Color.argb(210,Color.red(accent),Color.green(accent),Color.blue(accent)); canvas.drawRoundRect(rect,18f,18f,paint); paint.style=Paint.Style.FILL
        }

        private fun arrow(canvas: Canvas, x: Float, y: Float, dx: Float, dy: Float, color: Int) {
            val path=Path(); val size=15f; val px=-dy; val py=dx
            path.moveTo(x+dx*size,y+dy*size); path.lineTo(x-dx*size*.65f+px*size*.75f,y-dy*size*.65f+py*size*.75f); path.lineTo(x-dx*size*.65f-px*size*.75f,y-dy*size*.65f-py*size*.75f); path.close()
            paint.color=Color.WHITE; canvas.drawPath(path,paint)
        }

        private fun drawLabel(canvas: Canvas, x: Float, y: Float, text: String, size: Float, color: Int, bold: Boolean) {
            paint.style=Paint.Style.FILL; paint.color=color; paint.textAlign=Paint.Align.CENTER; paint.textSize=size; paint.typeface=if(bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            text.split('\n').forEachIndexed { index,line -> canvas.drawText(line,x,y+index*(size*1.12f),paint) }
        }
    }

    private fun buildRoomPage() {
        roomRoot.removeAllViews()
        addText(roomRoot, tr("نمای دوبعدی و سه‌بعدی سالن", "2D and 3D room views"), 22f, white, true, bottom = 3)
        addText(roomRoot, tr("ابعاد از ورودی‌های سالن خوانده می‌شوند؛ مدل تجهیزات و چیدمان شماتیک است.", "Dimensions follow the room inputs; equipment and layout are schematic."), 12f, muted, bottom = 10)
        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = layoutDir }
        roomRoot.addView(controls, lp(bottom = 8))
        val plan = Button(this).apply {
            text = tr("پلان دوبعدی", "2D plan"); isAllCaps = false
            setOnClickListener { roomIsometric = false; buildRoomPage() }
            setTextColor(if (roomIsometric) muted else white); background = shape(if (roomIsometric) panel2 else mint, 12)
        }
        val model = Button(this).apply {
            text = tr("نمای سه‌بعدی", "3D view"); isAllCaps = false
            setOnClickListener { roomIsometric = true; buildRoomPage() }
            setTextColor(if (roomIsometric) white else muted); background = shape(if (roomIsometric) mint else panel2, 12)
        }
        controls.addView(plan, LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginEnd = dp(4) })
        controls.addView(model, LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginStart = dp(4) })
        if (roomIsometric) {
            val reset = Button(this).apply {
                text = tr("بازنشانی زاویهٔ دید", "Reset view"); isAllCaps = false
                setTextColor(white); background = shape(panel2, 10)
                setOnClickListener { buildRoomPage() }
            }
            roomRoot.addView(reset, lp(bottom = 8))
        }
        roomViewContainer = FrameLayout(this).apply { background = shape(panel, 16) }
        roomRoot.addView(roomViewContainer, lp(bottom = 8).apply { height = dp(460) })
        roomViewContainer.addView(RoomVisualizationView(roomIsometric), FrameLayout.LayoutParams(-1, -1))
        addText(roomRoot, if (roomIsometric)
            tr("برای چرخاندن مدل، انگشت را روی تصویر بکشید. در و محل تجهیزات برای نمایش شماتیک‌اند.", "Drag the model to rotate it. Door and equipment locations are schematic.")
        else tr("ابعاد پلان از بالا نمایش داده شده‌اند؛ تعداد و محل پالت‌ها صرفاً نمایشی است.", "Plan dimensions are shown from above; pallet count and placement are illustrative."), 11f, orange, bottom = 12)
    }

    private inner class RoomVisualizationView(private val is3d: Boolean) : View(this@MainActivity) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private var yaw = -0.62f
        private var pitch = 0.50f
        private var touchX = 0f
        private var touchY = 0f
        private var rotating = false
        private val dragSlop = ViewConfiguration.get(this@MainActivity).scaledTouchSlop
        private val cyan = Color.rgb(64, 205, 217)
        private val floorColor = Color.rgb(19, 57, 75)

        init { setBackgroundColor(Color.TRANSPARENT); contentDescription = tr("نمای شماتیک سالن سردخانه", "Schematic cold-room view") }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat(); val h = height.toFloat()
            p.shader = LinearGradient(0f, 0f, w, h, Color.rgb(5, 23, 36), Color.rgb(12, 43, 59), Shader.TileMode.CLAMP)
            canvas.drawRoundRect(0f, 0f, w, h, dp(16).toFloat(), dp(16).toFloat(), p); p.shader = null
            if (is3d) drawIsometric(canvas, w, h) else drawPlan(canvas, w, h)
            if (is3d && isShown) postInvalidateDelayed(65L)
        }

        private fun drawPlan(canvas: Canvas, w: Float, h: Float) {
            val l = num("length").takeIf { it.isFinite() && it > 0 }?.toFloat() ?: 1f
            val d = num("width").takeIf { it.isFinite() && it > 0 }?.toFloat() ?: 1f
            val margin = 52f
            val scale = min((w - margin * 2f) / d, (h - margin * 2f) / l).coerceAtLeast(.1f)
            val rw = d * scale; val rl = l * scale
            val left = (w - rw) / 2f; val top = (h - rl) / 2f + 5f
            val room = RectF(left, top, left + rw, top + rl)
            // Concrete floor slab, insulated panel wall thickness, and soft contact shadow.
            p.color = Color.argb(125, 0, 0, 0); canvas.drawRoundRect(RectF(room.left+6f,room.top+8f,room.right+6f,room.bottom+8f),10f,10f,p)
            p.shader = LinearGradient(room.left,room.top,room.right,room.bottom,intArrayOf(Color.rgb(108,127,129),Color.rgb(63,84,91),Color.rgb(40,64,74)),null,Shader.TileMode.CLAMP)
            canvas.drawRoundRect(room,5f,5f,p); p.shader = null
            // Wall core and clean inner metal liner.
            p.style = Paint.Style.STROKE; p.strokeWidth = 9f; p.color = Color.rgb(30,48,57); canvas.drawRect(room,p)
            p.strokeWidth = 3.2f; p.color = Color.rgb(173,197,196); canvas.drawRect(RectF(room.left+5f,room.top+5f,room.right-5f,room.bottom-5f),p)
            p.strokeWidth = 1.2f; p.color = Color.argb(150,222,239,237); canvas.drawRect(RectF(room.left+9f,room.top+9f,room.right-9f,room.bottom-9f),p); p.style = Paint.Style.FILL
            // Large insulated floor panels replace the dense graph-paper grid.
            p.color = Color.argb(55, 215, 232, 228)
            for (i in 1..3) { val x = room.left + rw*i/4f; canvas.drawLine(x,room.top+6f,x,room.bottom-6f,p) }
            for (i in 1..5) { val y = room.top + rl*i/6f; canvas.drawLine(room.left+6f,y,room.right-6f,y,p) }
            p.color = Color.argb(90, 225, 238, 233)
            canvas.drawLine(room.left+3f,room.top+3f,room.right-3f,room.top+3f,p)
            // Evaporator housing, coil fins and three recognizable fan guards.
            val evW = min(rw * .68f, max(58f, rw * .46f))
            val ev = RectF(w/2f-evW/2f, room.top+13f, w/2f+evW/2f, room.top+42f)
            p.color = Color.argb(90,0,0,0); canvas.drawRoundRect(RectF(ev.left+2f,ev.top+3f,ev.right+2f,ev.bottom+3f),8f,8f,p)
            p.shader = LinearGradient(ev.left,ev.top,ev.right,ev.bottom,intArrayOf(Color.rgb(179,197,196),Color.rgb(80,107,117),Color.rgb(36,58,68)),null,Shader.TileMode.CLAMP)
            canvas.drawRoundRect(ev,7f,7f,p); p.shader = null
            p.color = Color.argb(170,228,237,231)
            for (i in 0..13) { val xx=ev.left+8f+i*(ev.width()-16f)/13f; canvas.drawLine(xx,ev.top+4f,xx,ev.bottom-4f,p) }
            for (i in 0..2) {
                val fx = ev.left + ev.width()*(.24f+i*.26f)
                p.color = Color.rgb(26,49,60); canvas.drawCircle(fx,ev.centerY(),8f,p)
                p.style = Paint.Style.STROKE; p.strokeWidth = 1.5f; p.color = Color.rgb(188,219,218); canvas.drawCircle(fx,ev.centerY(),7f,p); p.style = Paint.Style.FILL
                canvas.save(); canvas.rotate((SystemClock.uptimeMillis()%1800L)/1800f*360f,fx,ev.centerY())
                p.color = Color.rgb(176,207,207)
                for (b in 0..3) { canvas.save(); canvas.rotate(b*90f,fx,ev.centerY()); canvas.drawRoundRect(RectF(fx-1.6f,ev.centerY()-6f,fx+1.6f,ev.centerY()+1f),2f,2f,p); canvas.restore() }
                canvas.restore()
            }
            drawRoomText(canvas, tr("اواپراتور", "EVAPORATOR"), w/2f, ev.bottom+16f, 13f, white, bold = true)
            // Distinct cold-air supply lanes and return path.
            drawAirRibbon(canvas, listOf(ev.left+ev.width()*.22f to ev.bottom+8f, left+rw*.25f to top+rl*.25f, left+rw*.28f to top+rl*.34f))
            drawAirRibbon(canvas, listOf(w/2f to ev.bottom+8f, w/2f to top+rl*.25f, w/2f to top+rl*.34f))
            drawAirRibbon(canvas, listOf(ev.left+ev.width()*.78f to ev.bottom+8f, left+rw*.75f to top+rl*.25f, left+rw*.72f to top+rl*.34f))
            drawRoomText(canvas, tr("جریان هوای سرد", "COLD AIR SUPPLY"), w/2f, top+rl*.34f, 12f, Color.rgb(151,231,241), bold = true)
            // Six illustrative pallet loads: timber runners with four visible cartons each.
            val palletCount = 6
            val boxW = min(rw*.42f,max(28f,rw*.23f)); val boxH = min(rl*.20f,max(24f,rl*.10f))
            for (i in 0 until palletCount) {
                val col=i%2; val row=i/2
                val cx=left+rw*(if(col==0).30f else .70f); val cy=top+rl*(.43f+row*.16f)
                val r=RectF(cx-boxW/2f,cy-boxH/2f,cx+boxW/2f,cy+boxH/2f)
                p.color = Color.argb(90,0,0,0); canvas.drawRoundRect(RectF(r.left+3f,r.top+5f,r.right+3f,r.bottom+6f),4f,4f,p)
                // Wooden pallet deck.
                p.color = Color.rgb(126,79,43); canvas.drawRoundRect(RectF(r.left-3f,r.bottom-3f,r.right+3f,r.bottom+7f),2f,2f,p)
                p.color = Color.rgb(190,139,82)
                for (s in 1..2) { val sx=r.left+(r.width()*s/3f); canvas.drawRect(sx-2f,r.bottom-2f,sx+2f,r.bottom+6f,p) }
                val gap=2.5f; val cw=(r.width()-gap*3f)/2f; val ch=(r.height()-gap*3f)/2f
                for (box in 0..3) {
                    val bx=r.left+gap+(box%2)*(cw+gap); val by=r.top+gap+(box/2)*(ch+gap)
                    val carton=RectF(bx,by,bx+cw,by+ch)
                    p.shader=LinearGradient(carton.left,carton.top,carton.right,carton.bottom,intArrayOf(Color.rgb(221,199,155),Color.rgb(173,139,93),Color.rgb(121,98,72)),null,Shader.TileMode.CLAMP)
                    canvas.drawRoundRect(carton,2.5f,2.5f,p); p.shader=null
                    p.color=Color.argb(210,240,222,184); canvas.drawLine(carton.left+2f,carton.top+2f,carton.right-2f,carton.top+2f,p)
                    p.color=Color.rgb(65,139,139); canvas.drawRect(carton.left+cw*.38f,carton.top+ch*.28f,carton.right-cw*.18f,carton.bottom-ch*.22f,p)
                    p.color=Color.argb(170,245,239,219); canvas.drawLine(carton.left+cw*.44f,carton.centerY(),carton.right-cw*.24f,carton.centerY(),p)
                }
            }
            // Near-wall insulated sliding door with a visible threshold and opening arc.
            val doorW=rw*.24f; val doorLeft=w/2f-doorW/2f; val doorRight=w/2f+doorW/2f
            p.color=Color.rgb(45,60,65); canvas.drawRect(doorLeft,room.bottom-6f,doorRight,room.bottom+4f,p)
            p.color=Color.rgb(193,208,204); canvas.drawRect(doorLeft+3f,room.bottom-3f,doorRight-3f,room.bottom+2f,p)
            p.style=Paint.Style.STROKE; p.strokeWidth=2.3f; p.color=orange
            canvas.drawLine(doorLeft,room.bottom,doorLeft,room.bottom-doorW*.70f,p)
            canvas.drawArc(RectF(doorLeft,room.bottom-doorW*.70f,doorLeft+doorW*.70f,room.bottom+doorW*.70f),270f,90f,false,p)
            p.style=Paint.Style.FILL
            drawDimension(canvas,room.left,room.right,room.bottom+23f,"${formatMeasure(d)} m")
            drawRoomText(canvas,"${formatMeasure(l)} m",room.left-9f,room.centerY(),14f,white,Paint.Align.RIGHT)
            drawRoomText(canvas,tr("پلان واقعی‌نما از بالا","INSULATED ROOM PLAN"),w/2f,25f,15f,white,bold=true)
            val height = num("height").takeIf { it.isFinite() && it > 0 }?.toFloat() ?: 0f
            drawRoomText(canvas, "H = ${formatMeasure(height)} m", w / 2f, 44f, 13f, muted)
        }

        private fun drawIsometric(canvas: Canvas, w: Float, h: Float) {
            val rawL = num("length").takeIf { it.isFinite() && it > 0 }?.toFloat() ?: 1f
            val rawW = num("width").takeIf { it.isFinite() && it > 0 }?.toFloat() ?: 1f
            val rawH = num("height").takeIf { it.isFinite() && it > 0 }?.toFloat() ?: 1f
            val maxDim = max(rawL, max(rawW, rawH)).coerceAtLeast(1f)
            val l = rawL / maxDim; val d = rawW / maxDim; val z = rawH / maxDim
            val extentX = kotlin.math.abs(kotlin.math.cos(yaw))*l + kotlin.math.abs(kotlin.math.sin(yaw))*d
            val extentY = (kotlin.math.abs(kotlin.math.sin(yaw))*l + kotlin.math.abs(kotlin.math.cos(yaw))*d)*kotlin.math.sin(pitch) + z*kotlin.math.cos(pitch)
            val unit = (min((w-76f)/extentX.coerceAtLeast(.1f),(h-128f)/extentY.coerceAtLeast(.1f))*.94f).coerceAtLeast(35f)
            val cx = w / 2f; val cy = h * .50f
            fun q(x: Float, y: Float, zz: Float): Pair<Float, Float> {
                val xx = x - l / 2f; val yy = y - d / 2f
                val rx = xx * kotlin.math.cos(yaw) - yy * kotlin.math.sin(yaw)
                val ry = xx * kotlin.math.sin(yaw) + yy * kotlin.math.cos(yaw)
                val sy = ry * kotlin.math.sin(pitch) - (zz - z / 2f) * kotlin.math.cos(pitch)
                return (cx + rx * unit) to (cy + sy * unit)
            }
            fun face(points: List<Triple<Float, Float, Float>>, color: Int, stroke: Int? = null) {
                val path = Path()
                points.map { q(it.first, it.second, it.third) }.forEachIndexed { index, pt -> if (index == 0) path.moveTo(pt.first, pt.second) else path.lineTo(pt.first, pt.second) }
                path.close()
                val bounds = RectF(); path.computeBounds(bounds, true)
                p.shader = LinearGradient(bounds.left, bounds.top, bounds.right.coerceAtLeast(bounds.left+1f), bounds.bottom.coerceAtLeast(bounds.top+1f),
                    intArrayOf(tint(color, 1.28f), color, tint(color, .70f)), null, Shader.TileMode.CLAMP)
                canvas.drawPath(path, p); p.shader = null
                if (stroke != null) { p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = stroke; canvas.drawPath(path, p); p.style = Paint.Style.FILL }
            }
            val c000 = Triple(0f, 0f, 0f); val c100 = Triple(l, 0f, 0f); val c110 = Triple(l, d, 0f); val c010 = Triple(0f, d, 0f)
            val c001 = Triple(0f, 0f, z); val c101 = Triple(l, 0f, z); val c111 = Triple(l, d, z); val c011 = Triple(0f, d, z)
            // Open-front cutaway: floor, rear wall and both insulated side walls.
            face(listOf(c000, c100, c110, c010), Color.rgb(20, 67, 83), cyan)
            face(listOf(c010, c110, c111, c011), Color.rgb(26, 83, 101), Color.rgb(65, 164, 180))
            face(listOf(c000, c010, c011, c001), Color.argb(220, 22, 75, 92), Color.rgb(56, 144, 161))
            face(listOf(c100, c110, c111, c101), Color.argb(190, 18, 61, 78), Color.rgb(49, 129, 151))
            // Door frame at the open front, with no assumed swing direction.
            val doorL = l * .39f; val doorR = l * .61f; val doorZ = z * .68f
            line3(canvas, q(doorL, 0f, 0f), q(doorL, 0f, doorZ), orange, 3f)
            line3(canvas, q(doorR, 0f, 0f), q(doorR, 0f, doorZ), orange, 3f)
            line3(canvas, q(doorL, 0f, doorZ), q(doorR, 0f, doorZ), orange, 3f)
            // Evaporator shown along the rear wall.
            val evLeft = l * .34f; val evRight = l * .66f; val evBottom = z * .70f; val evTop = z * .82f
            face(listOf(Triple(evLeft,d,evBottom), Triple(evRight,d,evBottom), Triple(evRight,d,evTop), Triple(evLeft,d,evTop)), Color.rgb(87, 143, 158), Color.rgb(170, 220, 225))
            for (i in 0..2) {
                val fx = evLeft + (evRight - evLeft) * (i + .5f) / 3f
                val center = q(fx, d, (evBottom + evTop) / 2f)
                drawRoomFan(canvas, center.first, center.second, unit * .055f, SystemClock.uptimeMillis() + i*170L)
            }
            // Insulated panel seams and soft ceiling lights give the cutaway depth.
            for (i in 1..5) {
                val seamX = l * i / 6f
                line3(canvas, q(seamX,d,0f), q(seamX,d,z), Color.argb(55, 205, 239, 239), 1.1f)
            }
            for (i in 1..4) {
                val seamY = d * i / 5f
                line3(canvas, q(0f,seamY,0f), q(0f,seamY,z), Color.argb(45, 205, 239, 239), 1f)
            }
            for (i in 1..5) {
                val seamY = d * i / 6f
                line3(canvas, q(0f,seamY,0f), q(l,seamY,0f), Color.argb(34, 173, 221, 225), 1f)
            }
            // Moving air particles show the evaporator discharge in this cutaway view.
            val phase = (SystemClock.uptimeMillis() % 1900L) / 1900f
            for (i in 0..5) {
                val x = l * (.27f + i*.09f)
                val y = d * (.42f + ((phase + i*.17f)%1f)*.38f)
                val pt = q(x,y,z*.66f)
                p.color = Color.argb(80, 74, 221, 239); canvas.drawCircle(pt.first, pt.second, unit*.025f, p)
                p.color = Color.argb(205, 151, 244, 250); canvas.drawCircle(pt.first, pt.second, unit*.009f, p)
            }
            // Illustrative pallet boxes inside the room.
            val palletXs = listOf(l * .25f, l * .55f)
            val palletYs = listOf(d * .22f, d * .48f, d * .74f)
            for (yy in palletYs) for (xx in palletXs) {
                val crateH = z * .18f
                drawBox(canvas, { x, y, zz -> q(x, y, zz) }, xx, yy, l * .18f, d * .17f, z * .055f, unit, Color.rgb(166,112,66))
                drawBox(canvas, { x, y, zz -> q(x, y, zz) }, xx, yy, l * .18f, d * .17f, crateH, unit, Color.rgb(143,164,159), z*.055f)
                drawBox(canvas, { x, y, zz -> q(x, y, zz) }, xx+l*.025f, yy+d*.025f, l*.13f, d*.12f, crateH*.62f, unit, Color.rgb(174,184,172), z*.235f)
            }
            // visible dimension labels and title
            drawRoomText(canvas, tr("سه‌بعدی — افقی بکشید تا بچرخد", "3D — swipe sideways to rotate"), w / 2f, 26f, 14f, white, bold = true)
            drawRoomText(canvas, "L ${formatMeasure(rawL)} m   W ${formatMeasure(rawW)} m   H ${formatMeasure(rawH)} m", w / 2f, h - 27f, 14f, muted)
        }

        private fun drawBox(canvas: Canvas, project: (Float, Float, Float) -> Pair<Float, Float>, x: Float, y: Float, dx: Float, dy: Float, dz: Float, unit: Float, color: Int, baseZ: Float = 0f) {
            fun poly(points: List<Triple<Float, Float, Float>>, color: Int) {
                val path = Path(); points.map { project(it.first, it.second, it.third) }.forEachIndexed { i, pt -> if (i == 0) path.moveTo(pt.first, pt.second) else path.lineTo(pt.first, pt.second) }; path.close()
                val bounds = RectF(); path.computeBounds(bounds, true)
                p.shader = LinearGradient(bounds.left,bounds.top,bounds.right.coerceAtLeast(bounds.left+1f),bounds.bottom.coerceAtLeast(bounds.top+1f),tint(color,1.2f),tint(color,.75f),Shader.TileMode.CLAMP)
                canvas.drawPath(path,p); p.shader = null
            }
            val a = Triple(x,y,baseZ); val b = Triple(x+dx,y,baseZ); val c = Triple(x+dx,y+dy,baseZ); val d = Triple(x,y+dy,baseZ)
            val at = Triple(x,y,baseZ+dz); val bt = Triple(x+dx,y,baseZ+dz); val ct = Triple(x+dx,y+dy,baseZ+dz); val dt = Triple(x,y+dy,baseZ+dz)
            poly(listOf(a,b,bt,at), tint(color,.78f)); poly(listOf(b,c,ct,bt), tint(color,.62f)); poly(listOf(at,bt,ct,dt), tint(color,1.15f))
            line3(canvas, project(at.first,at.second,at.third), project(bt.first,bt.second,bt.third), Color.argb(170,235,245,242), 1.2f)
        }

        private fun line3(canvas: Canvas, a: Pair<Float, Float>, b: Pair<Float, Float>, color: Int, width: Float) {
            p.color = color; p.strokeWidth = width; p.style = Paint.Style.STROKE; canvas.drawLine(a.first, a.second, b.first, b.second, p); p.style = Paint.Style.FILL
        }

        private fun tint(color: Int, factor: Float): Int = Color.argb(Color.alpha(color),
            (Color.red(color)*factor).toInt().coerceIn(0,255),
            (Color.green(color)*factor).toInt().coerceIn(0,255),
            (Color.blue(color)*factor).toInt().coerceIn(0,255))

        private fun drawAirRibbon(canvas: Canvas, points: List<Pair<Float, Float>>) {
            val path = Path().apply {
                moveTo(points[0].first, points[0].second)
                quadTo(points[1].first, points[1].second, points[2].first, points[2].second)
            }
            p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
            p.color = Color.argb(50, 89, 226, 245); p.strokeWidth = 18f; canvas.drawPath(path,p)
            p.color = Color.argb(205, 91, 211, 239); p.strokeWidth = 4f; canvas.drawPath(path,p)
            p.style = Paint.Style.FILL
            val end = points.last()
            val head = Path().apply { moveTo(end.first,end.second+10f); lineTo(end.first-8f,end.second-7f); lineTo(end.first+8f,end.second-7f); close() }
            p.color = Color.argb(210, 115, 224, 242); canvas.drawPath(head,p)
        }

        private fun drawRoomFan(canvas: Canvas, x: Float, y: Float, radius: Float, time: Long) {
            p.color = Color.argb(100,0,0,0); canvas.drawCircle(x+1.5f,y+2f,radius+2f,p)
            p.color = Color.rgb(19,48,61); canvas.drawCircle(x,y,radius+1.5f,p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 1.2f; p.color = Color.rgb(185,221,223); canvas.drawCircle(x,y,radius,p); p.style = Paint.Style.FILL
            val save = canvas.save(); canvas.rotate((time%1800L)/1800f*360f,x,y)
            p.color = Color.rgb(199,226,225)
            repeat(5) { i ->
                canvas.save(); canvas.rotate(i*72f,x,y)
                val blade = Path().apply { moveTo(x,y-1f); quadTo(x+radius*.85f,y-radius*.2f,x+radius*.3f,y-radius*.75f); quadTo(x+radius*.1f,y-radius*.55f,x,y-1f); close() }
                canvas.drawPath(blade,p); canvas.restore()
            }
            p.color = Color.rgb(32,62,72); canvas.drawCircle(x,y,radius*.22f,p); canvas.restoreToCount(save)
        }

        private fun drawDimension(canvas: Canvas, x1: Float, x2: Float, y: Float, label: String) {
            p.color = Color.rgb(90, 177, 191); p.strokeWidth = 1.5f; canvas.drawLine(x1, y, x2, y, p)
            canvas.drawLine(x1, y - 5f, x1, y + 5f, p); canvas.drawLine(x2, y - 5f, x2, y + 5f, p)
            drawRoomText(canvas, label, (x1 + x2) / 2f, y + 18f, 15f, white, bold = true)
        }

        private fun drawRoomText(canvas: Canvas, text: String, x: Float, y: Float, size: Float, color: Int, align: Paint.Align = Paint.Align.CENTER, bold: Boolean = false) {
            p.style = Paint.Style.FILL; p.color = color; p.textAlign = align; p.textSize = size * resources.displayMetrics.density.coerceAtMost(1.4f); p.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            canvas.drawText(text, x, y, p)
        }

        private fun formatMeasure(value: Float): String = "%.1f".format(java.util.Locale.US, value).trimEnd('0').trimEnd('.')

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (!is3d) return false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> { touchX = event.x; touchY = event.y; rotating = false; return true }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.x - touchX; val dy = event.y - touchY
                    if (!rotating && kotlin.math.abs(dx) > dragSlop && kotlin.math.abs(dx) > kotlin.math.abs(dy)*1.1f) {
                        rotating = true
                        parent?.requestDisallowInterceptTouchEvent(true)
                    }
                    if (!rotating) return false
                    yaw += dx * .014f
                    pitch = (pitch + dy * .0045f).coerceIn(.12f, .92f)
                    touchX = event.x; touchY = event.y; invalidate(); return true
                }
                MotionEvent.ACTION_UP -> { parent?.requestDisallowInterceptTouchEvent(false); if (!rotating) performClick(); rotating=false; return true }
                MotionEvent.ACTION_CANCEL -> { parent?.requestDisallowInterceptTouchEvent(false); rotating=false; return true }
            }
            return true
        }

        override fun performClick(): Boolean { super.performClick(); return true }
    }

    private fun section(title: String, subtitle: String) {
        addText(root, title, 17f, white, true, top = 14, bottom = 2)
        addText(root, subtitle, 11.5f, muted, bottom = 8)
    }

    private fun fieldGrid(keys: List<String>) {
        val c = card(); root.addView(c, lp(bottom = 8)); fieldGridInto(c, keys)
    }

    private fun fieldGridInto(parent: LinearLayout, keys: List<String>) {
        var row: LinearLayout? = null
        keys.forEachIndexed { index, key ->
            if (index % 2 == 0) {
                row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = layoutDir }
                parent.addView(row, lp(bottom = if (index + 2 < keys.size) 7 else 0))
            }
            val cell = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutDirection = layoutDir }
            row!!.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (index % 2 == 0) marginEnd = dp(5) else marginStart = dp(5)
            })
            addLabel(cell, labels[key] ?: key)
            val edit = EditText(this).apply {
                setSingleLine(true); textSize = 14f; setTextColor(white); setHintTextColor(muted); hint = "0"
                inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL or android.text.InputType.TYPE_NUMBER_FLAG_SIGNED
                background = shape(panel2, 12); setPadding(dp(12), dp(9), dp(12), dp(9))
                textDirection = View.TEXT_DIRECTION_LTR
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                setSelectAllOnFocus(true)
                setText(defaults[key] ?: "")
            }
            fields[key] = edit
            if (key == "inventory") {
                edit.addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { if (!updatingAuto && !restoringUi) inventoryEdited = true }
                    override fun afterTextChanged(s: Editable?) {}
                })
            }
            if (key in listOf("length", "width", "height")) {
                edit.addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { updateAutoValues() }
                    override fun afterTextChanged(s: Editable?) {}
                })
            }
            if (key == "inside") {
                edit.addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { if (!manualRespiration) updateRespirationRate() }
                    override fun afterTextChanged(s: Editable?) {}
                })
            }
            if (key == "resp") {
                edit.addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                        if (!updatingRespiration && !restoringUi) {
                            manualRespiration = true
                            if (::respirationInfo.isInitialized) respirationInfo.text = textOf("نرخ تنفس دستی وارد شده است؛ برای برگشت به دیتابیس، دکمهٔ خودکار را بزنید.")
                        }
                    }
                    override fun afterTextChanged(s: Editable?) {}
                })
            }
            cell.addView(edit, lp(top = 4))
        }
        if (keys.size % 2 == 1) row?.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; layoutDirection = layoutDir; setPadding(dp(14), dp(14), dp(14), dp(14)); background = shape(panel, 18)
    }
    private fun addLabel(parent: LinearLayout, text: String) { addText(parent, text, 11.5f, muted) }
    private fun addText(parent: LinearLayout, text: String, size: Float, color: Int, bold: Boolean = false, top: Int = 0, bottom: Int = 0): TextView {
        val v = TextView(this).apply { this.text = textOf(text); textSize = size; setTextColor(color); gravity = if (isEnglish) Gravity.LEFT else Gravity.RIGHT; textDirection = if (isEnglish) View.TEXT_DIRECTION_LTR else View.TEXT_DIRECTION_RTL; if (bold) typeface = Typeface.DEFAULT_BOLD }
        parent.addView(v, lp(top = top, bottom = bottom)); return v
    }
    private fun spinner(items: List<String>): Spinner {
        val a = ArrayAdapter(this, android.R.layout.simple_spinner_item, items).also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
        return Spinner(this).apply { adapter = a; background = shape(panel2, 12); setPadding(dp(9), 2, dp(9), 2) }
    }
    private fun lp(top: Int = 0, bottom: Int = 0): LinearLayout.LayoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(top); bottomMargin = dp(bottom) }
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun shape(color: Int, radius: Int): GradientDrawable = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }

    private fun num(key: String): Double = fields[key]?.text?.toString()?.trim()?.replace(',', '.')?.toDoubleOrNull() ?: Double.NaN
    private fun put(key: String, value: Double) { fields[key]?.setText(if (value.isFinite()) "%.2f".format(java.util.Locale.US, value).trimEnd('0').trimEnd('.') else "0") }
    private fun putOptional(key: String, value: Double?) { fields[key]?.setText(value?.let { "%.3f".format(java.util.Locale.US, it).trimEnd('0').trimEnd('.') } ?: "") }

    private fun updateModeButtons() {
        manualButton.setTextColor(if (autoMode) muted else white); manualButton.background = shape(if (autoMode) panel2 else mint, 12)
        autoButton.setTextColor(if (autoMode) white else muted); autoButton.background = shape(if (autoMode) mint else panel2, 12)
    }
    private fun updateAutoValues() {
        val volume = num("length") * num("width") * num("height")
        if (volume.isFinite() && volume > 0) {
            updatingAuto = true
            try {
                if (autoMode) put("mass", volume / 4.0 * 100.0)
                if (!inventoryEdited) put("inventory", volume / 4.0 * 1000.0)
            } finally { updatingAuto = false }
        }
    }
    private var inventoryEdited = false

    private fun selectProduct(index: Int) {
        if (products.isEmpty()) return
        selectedProduct = index.coerceIn(0, products.lastIndex)
        val p = products[selectedProduct]
        refreshSelectedProductDisplay()
        putOptional("cpA", p.cpA); putOptional("cpB", p.cpB); putOptional("freeze", p.freeze); putOptional("latent", p.latent)
        // Product property fields are used directly in calculation; absent data remains explicit.
        selected = p
        manualRespiration = false
        updateRespirationRate()
    }
    private var selected: Product? = null

    private fun refreshSelectedProductDisplay() {
        val p = products.getOrNull(selectedProduct) ?: return
        if (::productButton.isInitialized) productButton.text = "${if (isEnglish) p.en else p.fa}  ›"
        if (::productInfo.isInitialized) productInfo.text = "${if (isEnglish) categoryName(p.group) else p.group}  •  ${if (isEnglish) p.en else p.fa}"
        selected = p
        if (manualRespiration && ::respirationInfo.isInitialized) respirationInfo.text = textOf("نرخ تنفس دستی وارد شده است؛ برای برگشت به دیتابیس، دکمهٔ خودکار را بزنید.")
        cycleDiagramIfReady()
    }

    private fun categoryName(value: String): String = when (value.lowercase()) {
        "fruits" -> "Fruits"; "vegetables" -> "Vegetables"; "meat" -> "Meat"; "fish" -> "Fish"; "dairy" -> "Dairy"; "other" -> "Other"; "vegetables and fruits" -> "Fruits and vegetables"; else -> value
    }

    private fun showProductPicker() {
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutDirection = layoutDir; setPadding(dp(16), dp(8), dp(16), 0) }
        val category = Spinner(this).apply { layoutDirection = layoutDir }
        val categoryOptions = listOf(textOf("همه دسته‌ها")) + productCategories.map { if (isEnglish) categoryName(it.key) else "${it.labelFa} | ${it.key}" }
        category.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, categoryOptions)
        val search = EditText(this).apply { hint = textOf("جست‌وجوی نام فارسی یا انگلیسی"); textSize = 15f; setSingleLine(true); textDirection = if (isEnglish) View.TEXT_DIRECTION_LTR else View.TEXT_DIRECTION_RTL }
        val list = ListView(this)
        content.addView(category, lp(bottom = 8)); content.addView(search, lp(bottom = 8)); content.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(390)))
        val dialog = AlertDialog.Builder(this).setTitle(textOf("انتخاب محصول")).setView(content).setNegativeButton(textOf("بستن"), null).create()
        var shown = products
        fun refresh(query: String) {
            val selectedCategory = category.selectedItemPosition.takeIf { it > 0 }?.let { productCategories.getOrNull(it - 1)?.key }
            shown = products.filter { p ->
                (selectedCategory == null || p.group.equals(selectedCategory, true)) &&
                    (query.isBlank() || p.fa.contains(query, true) || p.en.contains(query, true) || p.group.contains(query, true))
            }
            list.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, shown.map { if (isEnglish) "${it.en}  •  ${categoryName(it.group)}" else "${it.fa}  •  ${it.en}" })
        }
        refresh("")
        category.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) {}
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) { refresh(search.text.toString()) }
        }
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { refresh(s?.toString().orEmpty()) }
            override fun afterTextChanged(s: Editable?) {}
        })
        list.setOnItemClickListener { _, _, position, _ -> selectProduct(products.indexOf(shown[position])); dialog.dismiss() }
        dialog.show()
    }

    private fun updateRespirationRate() {
        if (!::respirationInfo.isInitialized || manualRespiration) return
        val p = selected ?: return
        val roomTemp = num("inside")
        if (!roomTemp.isFinite()) return
        val estimate = respirationRateFor(p, roomTemp)
        updatingRespiration = true
        try { fields["resp"]?.setText(estimate.rate?.let { "%.3f".format(java.util.Locale.US, it).trimEnd('0').trimEnd('.') } ?: "") }
        finally { updatingRespiration = false }
        respirationInfo.text = estimate.note
        respirationInfo.setTextColor(if (estimate.rate == null) orange else muted)
        cycleDiagramIfReady()
    }

    private fun respirationRateFor(product: Product, roomTemp: Double): RespResult {
        val tf = product.freeze
        if (tf != null && roomTemp <= tf) return RespResult(0.0, textOf("تنفس خودکار = صفر؛ دمای اتاق در نقطهٔ انجماد یا پایین‌تر است (فرض مدل)."))
        if (!needsRespirationRate(product))
            return RespResult(0.0, textOf("این محصول زنده و تازه نیست؛ بار تنفس برای آن اعمال نمی‌شود."))
        if (roomTemp < 0) return RespResult(null, textOf("برای این دمای زیر صفر، دادهٔ تنفس قابل اتکا پیدا نشد؛ نرخ را بررسی یا دستی وارد کنید."))
        val direct = directRespirationMatch(product.en)
        if (direct != null) lookupRespirationGroup(direct.first, direct.second, roomTemp, false)?.let { return it }
        val ownGroups = productRespirationGroups(product)
        for (group in ownGroups) lookupRespirationGroup(group, null, roomTemp, false)?.let { return it }
        for (group in proxyRespirationGroups(product)) {
            if (group !in ownGroups) lookupRespirationGroup(group, null, roomTemp, true)?.let { return it }
        }
        for (group in respirationSecondaryAnalogs(product)) {
            if (group !in ownGroups) lookupRespirationGroup(group, null, roomTemp, true)?.let { return it }
        }
        return RespResult(null, if (isEnglish) "No rate was found at ${"%.1f".format(java.util.Locale.US, roomTemp)}°C. Zero does not mean the real rate is zero; review the value manually." else "در دمای ${"%.1f".format(java.util.Locale.US, roomTemp)}°C نرخ عددی پیدا نشد؛ صفر به معنی نرخ واقعی صفر نیست. نرخ را دستی بررسی کنید.")
    }

    private fun needsRespirationRate(product: Product): Boolean {
        if (!product.group.equals("Fruits", true) && !product.group.equals("Vegetables", true)) return false
        val name = product.en.lowercase()
        return listOf(", dried", ", cured", "freeze-dried", "dehydrated", "raisins", "prunes, dried").none { name.contains(it) }
    }

    private fun lookupRespirationGroup(group: String, preferred: String?, roomTemp: Double, similar: Boolean): RespResult? {
        val rows = respirationRecords.filter { it.group.equals(group, true) }
            .let { values -> if (preferred == null) values else values.sortedBy { if (it.name.equals(preferred, true)) 0 else 1 } }
        for (record in rows) {
            val points = record.temps.mapIndexedNotNull { i, raw ->
                val value = parseRespirationValue(raw)
                if (value == null) null else Triple(i * 5.0, value, raw.trim())
            }
            val exact = points.firstOrNull { kotlin.math.abs(it.first - roomTemp) < 1e-7 }
            if (exact != null) {
                val ranged = exact.second.low != exact.second.high
                val note = respirationSourceNote(group, record.name, roomTemp, similar, null,
                    if (ranged) "بازهٔ ثبت‌شده ${exact.third} و مقدار میانی آن" else null)
                return RespResult(exact.second.value, note)
            }
            for (i in 0 until points.size - 1) {
                val low = points[i]; val high = points[i + 1]
                if (roomTemp > low.first && roomTemp < high.first) {
                    val rate = low.second.value + (high.second.value - low.second.value) * (roomTemp - low.first) / (high.first - low.first)
                    val ranges = if (low.second.low != low.second.high || high.second.low != high.second.high)
                        "بازه‌های ${low.third} در ${low.first.toInt()}°C و ${high.third} در ${high.first.toInt()}°C؛ درون‌یابی از میانهٔ بازه‌ها"
                    else null
                    return RespResult(rate, respirationSourceNote(group, record.name, roomTemp, similar, low.first to high.first, ranges))
                }
            }
        }
        return null
    }

    private fun parseRespirationValue(raw: String): RespValue? {
        val value = raw.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0 }
        if (value != null) return RespValue(value, value, value)
        val normalized = raw.trim().replace('–', '-').replace('—', '-')
        val match = Regex("^(\\d+(?:\\.\\d+)?)\\s*-\\s*(\\d+(?:\\.\\d+)?)$").matchEntire(normalized) ?: return null
        val low = match.groupValues[1].toDoubleOrNull() ?: return null
        val high = match.groupValues[2].toDoubleOrNull() ?: return null
        if (low < 0 || high < low) return null
        return RespValue((low + high) / 2.0, low, high)
    }

    private fun respirationSourceNote(group: String, record: String, roomTemp: Double, similar: Boolean, bracket: Pair<Double, Double>?, rangeNote: String?): String {
        if (isEnglish) {
            val range = bracket?.let { " interpolated from ${"%.0f".format(java.util.Locale.US, it.first)} to ${"%.0f".format(java.util.Locale.US, it.second)}°C" }.orEmpty()
            val label = if (similar) "Database analog estimate" else if (rangeNote != null) "Database range midpoint" else "Database respiration rate"
            val warning = if (similar || rangeNote != null) "; approximate; verify for design" else ""
            return "$label: $group / $record$range at ${"%.1f".format(java.util.Locale.US, roomTemp)}°C$warning."
        }
        val range = bracket?.let { " با درون‌یابی ${"%.0f".format(java.util.Locale.US, it.first)} تا ${"%.0f".format(java.util.Locale.US, it.second)}°C" }.orEmpty()
        val label = if (similar) "برآورد مشابه از دیتابیس" else if (rangeNote != null) "میانهٔ بازهٔ دیتابیس" else "نرخ تنفس دیتابیس"
        val sourceRange = rangeNote?.let { "؛ $it" }.orEmpty()
        val warning = if (similar || rangeNote != null) "؛ مقدار تقریبی است و برای طراحی تأیید شود" else ""
        return "$label: $group / $record$range در ${"%.1f".format(java.util.Locale.US, roomTemp)}°C$sourceRange$warning."
    }

    private fun productRespirationGroups(product: Product): List<String> {
        val n = product.en.lowercase()
        val knownGroups = respirationRecords.map { it.group }.distinct()
        val aliases = when {
            listOf("blackberr", "blueberr", "cranberr", "currant", "gooseberr", "raspberr", "strawberr").any { n.contains(it) } -> listOf("Berries")
            "nectarine" in n -> listOf("Peaches")
            "tangerine" in n -> listOf("Oranges")
            "cantaloupe" in n -> listOf("Melons")
            "potatoes, sweet" in n || "yams" in n -> listOf("Sweet Potatoes")
            "pomegranates" in n -> listOf("Berries", "Grapes")
            "pumpkin" in n -> listOf("Squash")
            "turnip greens" in n || "collards" in n || "kale" in n -> listOf("Spinach", "Cabbage")
            else -> emptyList()
        }
        val matching = knownGroups.filter { group -> n.contains(group.lowercase()) || group.lowercase().contains(n) }
            .sortedByDescending { it.length }
        return (aliases + matching).distinct()
    }

    private fun directRespirationMatch(name: String): Pair<String, String>? = when (name.trim().lowercase()) {
        "apples, fresh" -> "Apples" to "Golden Delicious"
        "oranges" -> "Oranges" to "Florida"
        "grapes, american" -> "Grapes" to "Labrusca, Concord"
        "grapes, european type" -> "Grapes" to "Thompson seedless"
        "carrots" -> "Carrots" to "Imperator, Texas"
        "lettuce, iceberg" -> "Lettuce" to "Head, California"
        "broccoli" -> "Broccoli" to "Broccoli, sprouting"
        "cauliflower" -> "Cauliflower" to "Texas"
        "corn, sweet, yellow" -> "Corn" to "Corn, sweet with husk, Texas"
        "celery" -> "Celery" to "New York, white"
        "cabbage" -> "Cabbage" to "Penn Statec"
        else -> null
    }

    private fun proxyRespirationGroups(product: Product): List<String> {
        val n = product.en.lowercase()
        return when {
            "artichokes, globe" in n -> listOf("Artichokes")
            "plums" in n -> listOf("Plums")
            "pomegranates" in n -> listOf("Berries", "Grapes")
            else -> emptyList()
        }
    }

    private fun respirationSecondaryAnalogs(product: Product): List<String> {
        val n = product.en.lowercase()
        if (product.group.equals("Fruits", true)) return when {
            listOf("berr", "currant", "gooseberr", "grape", "pomegran").any { n.contains(it) } -> listOf("Grapes", "Peaches")
            listOf("lemon", "lime", "tangerine", "grapefruit").any { n.contains(it) } -> listOf("Oranges", "Grapes")
            listOf("melon", "cantaloupe").any { n.contains(it) } -> listOf("Peaches", "Grapes")
            listOf("pear", "quince", "apple").any { n.contains(it) } -> listOf("Apples", "Peaches")
            else -> listOf("Peaches", "Apples", "Grapes")
        }
        return when {
            listOf("leaves", "greens", "kale", "collards", "endive", "spinach", "lettuce", "parsley", "watercress").any { n.contains(it) } -> listOf("Lettuce", "Spinach", "Celery")
            listOf("root", "turnip", "beets", "radish", "potato", "yam", "parsnip", "rutabaga", "salsify").any { n.contains(it) } -> listOf("Carrots", "Horseradish", "Onions")
            listOf("onions", "garlic", "leeks").any { n.contains(it) } -> listOf("Onions", "Celery")
            listOf("tomato", "pepper", "eggplant", "cucumber").any { n.contains(it) } -> listOf("Peaches", "Cauliflower")
            listOf("corn", "pea", "bean").any { n.contains(it) } -> listOf("Corn", "Cauliflower")
            listOf("celery", "celeriac").any { n.contains(it) } -> listOf("Celery", "Carrots")
            else -> listOf("Cauliflower", "Carrots", "Celery")
        }
    }

    private fun calculate() {
        try {
            val optionalProductFields = setOf("cpA", "cpB", "freeze", "latent")
            val v = fields.keys.filterNot { it in optionalProductFields }.associateWith { num(it) }
            val bad = v.filterValues { !it.isFinite() }.keys
            require(bad.isEmpty()) { "فیلد عددی نامعتبر است: ${bad.joinToString()}" }
            val L=v.getValue("length"); val W=v.getValue("width"); val H=v.getValue("height")
            val hours=v.getValue("hours"); val pull=v.getValue("pull")
            require(L>0 && W>0 && H>0 && hours in 0.1..24.0 && pull in 0.1..24.0) { "ابعاد، ساعات کار یا زمان پایین‌آوری را بررسی کنید." }
            require(v.getValue("inventory") >= 0 && v.getValue("mass") >= 0 && v.getValue("resp") >= 0) { "موجودی، ورودی روزانه یا نرخ تنفس نمی‌تواند منفی باشد." }
            val p = selected ?: error("یک محصول انتخاب کنید")
            val tin=v.getValue("entry"); val tfinal=v.getValue("final"); val kg=if(autoMode) L*W*H/4*100.0 else v.getValue("mass")
            val cpA=fields["cpA"]?.text?.toString()?.trim()?.replace(',', '.')?.toDoubleOrNull() ?: p.cpA
            val cpB=fields["cpB"]?.text?.toString()?.trim()?.replace(',', '.')?.toDoubleOrNull() ?: p.cpB
            val freeze=fields["freeze"]?.text?.toString()?.trim()?.replace(',', '.')?.toDoubleOrNull() ?: p.freeze
            val latent=fields["latent"]?.text?.toString()?.trim()?.replace(',', '.')?.toDoubleOrNull() ?: p.latent
            val latentFraction=num("latentFrac").coerceIn(0.0,100.0)/100.0
            var energy=0.0
            if (kg>0 && tin>tfinal) {
                val cpAbove=cpA ?: error("ظرفیت گرمایی بالای نقطه انجماد برای این محصول ثبت نشده است.")
                if (freeze == null) {
                    require(tfinal >= 0) { "نقطه انجماد محصول موجود نیست؛ دمای نهایی زیر صفر قابل محاسبه نیست." }
                    energy=kg*cpAbove*(tin-tfinal)/3600.0
                } else if (tfinal >= freeze) energy=kg*cpAbove*(tin-tfinal)/3600.0
                else {
                    val cpBelow=cpB ?: error("ظرفیت گرمایی زیر نقطه انجماد ثبت نشده است.")
                    val latentHeat=latent ?: error("گرمای نهان انجماد محصول ثبت نشده است.")
                    val above=max(0.0, tin-freeze)*cpAbove
                    val phase=if(tin>freeze) latentHeat*latentFraction else 0.0
                    val below=max(0.0, freeze-tfinal)*cpBelow
                    energy=kg*(above+phase+below)/3600.0
                }
            }
            val wall=2*(L+W)*H; val roof=L*W; val volume=L*W*H
            val dT=max(0.0,v.getValue("outside")-v.getValue("inside"))
            val floorDT=max(0.0,v.getValue("ground")-v.getValue("inside"))
            val transDaily=(wall*v.getValue("uwall")+roof*v.getValue("uroof"))*dT/1000*24 + roof*v.getValue("ufloor")*floorDT/1000*24
            val airDelta=max(0.0, moistH(v.getValue("outside"),v.getValue("rhout"))-moistH(v.getValue("inside"),v.getValue("rhin")))
            val infiltrationDaily=volume*max(0.0,v.getValue("ach"))*max(0.0,v.getValue("density"))*airDelta/3600.0
            val internalDaily=roof*v.getValue("lightW")*v.getValue("lightH")/1000 + v.getValue("people")*v.getValue("peopleW")*v.getValue("peopleH")/1000 + v.getValue("fanW")*v.getValue("fanH")/1000 + v.getValue("defrost")
            val respiration=v.getValue("inventory")*v.getValue("resp")*24/(1_000_000.0*hours)
            val transmission=transDaily/hours; val productLoad=energy/pull; val infiltration=infiltrationDaily/hours; val internal=internalDaily/hours
            val base=transmission+productLoad+infiltration+internal+respiration
            val final=base*(1+max(0.0,v.getValue("safety"))/100)
            val tr=final/3.51685284
            val mode=listOf("CHILLER","FREEZER","BLAST FREEZER")[modeSpinner.selectedItemPosition]
            val gas=if(refrigerantSpinner.selectedItemPosition==1) "R404A" else "R22"
            val te=v.getValue("inside")-8.0
            val tc=v.getValue("outside")+10.0
            val picks=equipmentPicks(gas,mode,final,te,tc)
            lastPicks = picks; lastTe = te; lastTc = tc
            updateCycleEquipmentLabels(picks)
            showResults(final,tr,transmission,productLoad,infiltration,internal,respiration,picks,te,tc)
            val respirationNote = respirationInfo.text.toString()
            val respirationNeedsReview = v.getValue("inventory") > 0 && (v.getValue("resp") == 0.0 && !(if (isEnglish) respirationNote.startsWith("Auto respiration = zero") else respirationNote.startsWith("تنفس خودکار = صفر")) || (if (isEnglish) respirationNote.contains("not found") else respirationNote.contains("پیدا نشد")) || (if (isEnglish) respirationNote.contains("verify") else respirationNote.contains("تأیید کنید")))
            statusText.text = if(respirationNeedsReview) textOf("توجه: نرخ تنفس این محصول یا دما نیاز به بررسی دارد. توضیح نرخ را در بخش محصول بخوانید.") else textOf("محاسبه انجام شد. ظرفیت‌ها را پیش از انتخاب نهایی با کاتالوگ سازنده تطبیق دهید.")
            statusText.setTextColor(if(respirationNeedsReview) orange else muted)
        } catch (e: Exception) {
            statusText.text = translateError(e.message ?: "ورودی‌ها را بررسی کنید.")
            statusText.setTextColor(orange)
            resultBox.removeAllViews()
        }
    }

    private fun translateError(message: String): String {
        if (!isEnglish) return message
        englishText[message]?.let { return it }
        return when {
            message.startsWith("فیلد عددی نامعتبر است:") -> "Invalid numeric field: ${message.substringAfter(':').trim()}"
            message.contains("ظرفیت گرمایی بالای نقطه انجماد") -> "Cp above freezing is missing for the selected product."
            message.contains("ظرفیت گرمایی زیر نقطه انجماد") -> "Cp below freezing is missing for the selected product."
            message.contains("گرمای نهان انجماد") -> "Latent heat is missing for the selected product."
            message.contains("نقطه انجماد محصول موجود نیست") -> "The product freezing point is missing; a below-zero final temperature cannot be calculated."
            message.contains("موجودی، ورودی روزانه یا نرخ تنفس") -> "Inventory, daily intake, and respiration rate cannot be negative."
            message.contains("ابعاد، ساعات کار یا زمان پایین‌آوری") -> "Check room dimensions, compressor hours, and pull-down time."
            message == "یک محصول انتخاب کنید" -> "Select a product."
            else -> message
        }
    }

    private fun moistH(t: Double, rh: Double): Double {
        val pv = min(100.0, max(0.0, satPv(t)*rh.coerceIn(0.0,100.0)/100.0))
        val w = 0.62198*pv/(101.325-pv)
        return 1.006*t+w*(2501+1.86*t)
    }
    private fun satPv(t: Double): Double {
        val tk=t+273.15
        val ln=if(t>=0) -5.8002206e3/tk+1.3914993-4.8640239e-2*tk+4.1764768e-5*tk*tk-1.4452093e-8*tk*tk*tk+6.5459673*kotlin.math.ln(tk)
        else -5.6745359e3/tk+6.3925247-9.677843e-3*tk+6.2215701e-7*tk*tk+2.0747825e-9*tk*tk*tk-9.484024e-13*tk*tk*tk*tk+4.1635019*kotlin.math.ln(tk)
        return kotlin.math.exp(ln)/1000.0
    }

    private fun equipmentPicks(gas: String, mode: String, need: Double, sst: Double, sdt: Double): List<Pick> {
        val groupGas=if(refrigerantSpinner.selectedItemPosition==2) "R22" else gas
        val names=groups[groupGas]?.get(mode) ?: return emptyList()
        val points=curves[groupGas].orEmpty()
        val picks=ArrayList<Pick>()
        for(name in names) {
            val key=name.removePrefix("BR")
            val rated=interpolate(points.filter { itModel(it, key) },sst,sdt) ?: continue
            if(rated.first<=0 || rated.second<=0) continue
            val n=ceil(need/rated.first-1e-10).toInt()
            if(n in 1..99) picks.add(Pick(name,n,rated.first*n,rated.second*n))
        }
        return picks.sortedWith(compareBy<Pick> { it.units }.thenBy { it.q/need-1 }).take(3)
    }

    private fun condenserSuggestions(pick: Pick, deltaT: Int = 10): List<EquipmentSuggestion> {
        val units = pick.units.coerceAtLeast(1)
        val dutyPerCompressor = pick.rejection / units
        val ratings = condenserCatalog.mapNotNull { model ->
            val capacity = model.dt[deltaT.toString()] ?: return@mapNotNull null
            if (capacity <= 0.0) null else model to capacity
        }
        val adequate = ratings.filter { it.second + 1e-8 >= dutyPerCompressor }
        val choices = (if (adequate.isNotEmpty()) adequate else ratings.sortedByDescending { it.second }.take(1))
            .sortedWith(compareBy<Pair<CondenserModel, Double>> { it.second - dutyPerCompressor }.thenBy { it.second })
            .take(3)
        return choices.map { (model, perUnit) -> EquipmentSuggestion(model.model, units, perUnit, perUnit * units) }
    }

    private fun evaporatorSuggestions(loadKW: Double, modeIndex: Int): List<EquipmentSuggestion> {
        val ratingIndex = when (modeIndex) { 0 -> 0; 2 -> 2; else -> 1 }
        return evaporatorCatalog.mapNotNull { model ->
            val perUnit = listOf(model.sc1, model.sc2, model.sc3)[ratingIndex]
            if (perUnit <= 0.0 || loadKW <= 0.0) null else {
                val units = ceil(loadKW / perUnit - 1e-10).toInt()
                if (units !in 1..99) null else EquipmentSuggestion(model.model, units, perUnit, units * perUnit)
            }
        }.sortedWith(compareBy<EquipmentSuggestion> { it.units }.thenBy { it.total - loadKW }).take(3)
    }
    // Product key matching uses the source workbook model suffix (e.g. BR12Z4-56.3 -> 12Z4-56.3).
    private fun itModel(p: Point, key: String): Boolean = p.model.removePrefix("BR") == key

    private fun interpolate(points: List<Point>, te: Double, tc: Double): Pair<Double,Double>? {
        val tes=points.map { it.sst }.distinct().sorted(); val tcs=points.map { it.sdt }.distinct().sorted()
        fun bounds(a: List<Double>, x: Double): Pair<Double,Double>? {
            if(a.isEmpty() || x<a.first()-1e-8 || x>a.last()+1e-8) return null
            val lo=a.lastOrNull { it<=x+1e-8 } ?: return null
            val hi=a.firstOrNull { it>=x-1e-8 } ?: return null
            return lo to hi
        }
        val (loTe,hiTe)=bounds(tes,te) ?: return null
        val (loTc,hiTc)=bounds(tcs,tc) ?: return null
        fun at(a:Double,b:Double)=points.firstOrNull { kotlin.math.abs(it.sst-a)<1e-7 && kotlin.math.abs(it.sdt-b)<1e-7 }
        val a=at(loTe,loTc)?:return null; val b=at(hiTe,loTc)?:return null; val c=at(loTe,hiTc)?:return null; val d=at(hiTe,hiTc)?:return null
        if(listOf(a,b,c,d).any { it.q<=0 || it.p<=0 }) return null
        val tw=if(hiTe==loTe) 0.0 else (te-loTe)/(hiTe-loTe)
        val cw=if(hiTc==loTc) 0.0 else (tc-loTc)/(hiTc-loTc)
        fun blend(x:Double,y:Double,z:Double,w:Double)=(x+(y-x)*tw)*(1-cw)+(z+(w-z)*tw)*cw
        return blend(a.q,b.q,c.q,d.q) to blend(a.p,b.p,c.p,d.p)
    }

    private fun showResults(final:Double,tr:Double,trans:Double,product:Double,infiltration:Double,internal:Double,resp:Double,picks:List<Pick>,te:Double,tc:Double) {
        resultBox.removeAllViews()
        val hero=card().apply { setBackgroundColor(panel2) }
        resultBox.addView(hero,lp(bottom=9))
        addText(hero,"ظرفیت نهایی موردنیاز",13f,muted,bottom=6)
        addText(hero,"%.2f kW".format(java.util.Locale.US,final),30f,mint,true,bottom=2)
        addText(hero,"%.2f TR".format(java.util.Locale.US,tr),17f,white,true)
        val breakdown=card(); resultBox.addView(breakdown,lp(bottom=9))
        addText(breakdown,"سهم بارها پیش از ضریب اطمینان",15f,white,true,bottom=8)
        listOf(tr("انتقال حرارت","Heat transmission") to trans,tr("محصول / پایین‌آوری","Product pull-down") to product,tr("نفوذ هوا","Air infiltration") to infiltration,tr("بار داخلی و دیفراست","Internal and defrost") to internal,tr("تنفس محصول","Product respiration") to resp).forEach { (name,value) ->
            val line=TextView(this).apply { text="$name     %.3f kW".format(java.util.Locale.US,value); textSize=13f; setTextColor(white); gravity=if(isEnglish) Gravity.LEFT else Gravity.RIGHT; textDirection=if(isEnglish) View.TEXT_DIRECTION_LTR else View.TEXT_DIRECTION_RTL; setPadding(0,dp(5),0,dp(5)) }
            breakdown.addView(line)
        }
        val equipment=card(); resultBox.addView(equipment,lp(bottom=10))
        addText(equipment,"پیشنهاد اولیه کمپرسور",15f,white,true,bottom=4)
        val gas=if(refrigerantSpinner.selectedItemPosition==2) "R507 (R22 ${tr("پروکسی","proxy")})" else refrigerantSpinner.selectedItem.toString()
        addText(equipment,"$gas  •  SST ${"%.1f".format(java.util.Locale.US,te)}°C  •  SDT ${"%.1f".format(java.util.Locale.US,tc)}°C\n${tr("یک کندانسور برای هر کمپرسور در فرض انتخاب","One condenser per compressor (assumption)")}",11.5f,muted,bottom=8)
        if(picks.isEmpty()) addText(equipment,textOf("در نقطه کار انتخاب‌شده، نقطه ظرفیت معتبر در دیتابیس پیدا نشد."),13f,orange)
        picks.forEachIndexed { i,p ->
            val title="${tr("پیشنهاد","Option")} ${i+1}  •  ${p.model}"
            addText(equipment,title,13f,if(i==0) mint else white,true,top=if(i==0) 0 else 8,bottom=3)
            addText(equipment,"${p.units} ${tr("دستگاه","units")}  |  Qc ${"%.2f".format(java.util.Locale.US,p.q)} kW  |  ${tr("توان","Power")} ${"%.2f".format(java.util.Locale.US,p.power)} kW\n${tr("دفع حرارت تقریبی هر بانک:","Approx. heat rejection per set:")} ${"%.2f".format(java.util.Locale.US,p.rejection)} kW",11.5f,muted)
            val condenserOptions = condenserSuggestions(p)
            val selectedCondenser = condenserOptions.firstOrNull()
            if (selectedCondenser != null) {
                val dutyPerUnit = p.rejection / p.units.coerceAtLeast(1)
                val adequate = selectedCondenser.perUnit + 1e-8 >= dutyPerUnit
                addText(equipment, "${tr("کندانسور پیشنهادی (DT 10 K):","Suggested condenser (DT 10 K):")} ${selectedCondenser.units} × ${selectedCondenser.model} | ${"%.2f".format(java.util.Locale.US,selectedCondenser.perUnit)} kW/${tr("دستگاه","unit")}${if (adequate) "" else " | ${tr("ظرفیت ناکافی","undersized")}"}", 11.5f, if (adequate) muted else orange, top = 3)
            } else addText(equipment,textOf("برای این نقطه، دادهٔ کندانسور در کاتالوگ پیدا نشد."),11.5f,orange,top=3)
            val evapOptions = evaporatorSuggestions(final, modeSpinner.selectedItemPosition)
            if (evapOptions.isNotEmpty()) {
                addText(equipment, "پیشنهادهای اواپراتور (ظرفیت اسمی):", 11.5f, muted, top = 3)
                evapOptions.forEach { e -> addText(equipment, if (isEnglish) "${e.units} × ${e.model} | ${"%.2f".format(java.util.Locale.US,e.total)} kW total" else "${e.units} × ${e.model} | ${"%.2f".format(java.util.Locale.US,e.total)} kW کل", 11f, muted) }
            } else addText(equipment,textOf("برای این حالت، دادهٔ اواپراتور مناسب پیدا نشد."),11.5f,orange,top=3)
        }
        addText(equipment,textOf("انتخاب‌های کندانسور و اواپراتور مقدماتی‌اند: کندانسور یک‌به‌یک با کمپرسور و اواپراتور بر اساس ظرفیت اسمی حالت انتخاب شده است. شرایط واقعی و کاتالوگ سازنده را پیش از خرید کنترل کنید."),11f,orange,top=10)
    }
}

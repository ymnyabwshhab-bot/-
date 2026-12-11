package com.ncorti.kotlin.template.app

import android.Manifest
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

data class CustomerItem(
    val id: Int,
    val name: String,
    val phone: String,
    var balance: Int,
    var txCount: Int
)

class MainActivity : AppCompatActivity() {

    private lateinit var dbHelper: DatabaseHelper
    private lateinit var recyclerView: RecyclerView
    private lateinit var txtTotals: TextView
    private lateinit var spinnerCategories: Spinner
    private val customersList = mutableListOf<CustomerItem>()
    private lateinit var adapter: CustomerAdapter
    private var currentCategoryId: Int? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        dbHelper = DatabaseHelper(this)
        recyclerView = findViewById(R.id.recycler_customers)
        txtTotals = findViewById(R.id.txt_totals)
        spinnerCategories = findViewById(R.id.spinner_categories)

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.SEND_SMS), 101)
        }

        adapter = CustomerAdapter(customersList) { customer ->
            showAddTransactionDialog(customer)
        }
        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerView.adapter = adapter

        setupCategoriesSpinner()

        findViewById<View>(R.id.btn_add_customer).setOnClickListener {
            showAddCustomerDialog()
        }

        findViewById<View>(R.id.btn_settings).setOnClickListener {
            showSettingsDialog()
        }

        loadCustomers()
    }

    private fun setupCategoriesSpinner() {
        val db = dbHelper.readableDatabase
        val categories = mutableListOf<String>()
        val categoryIds = mutableListOf<Int>()

        val cursor = db.rawQuery("SELECT id, name FROM categories", null)
        cursor.use {
            while (it.moveToNext()) {
                categoryIds.add(it.getInt(0))
                categories.add(it.getString(1))
            }
        }

        if (categoryIds.isEmpty()) {
            categories.add("عام")
            categoryIds.add(1)
        }

        currentCategoryId = categoryIds.firstOrNull()

        val spinnerAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, categories)
        spinnerCategories.adapter = spinnerAdapter
        spinnerCategories.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                (view as? TextView)?.setTextColor(Color.WHITE)
                if (position in categoryIds.indices) {
                    currentCategoryId = categoryIds[position]
                    loadCustomers()
                }
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun loadCustomers() {
        customersList.clear()
        val categoryId = currentCategoryId ?: 1
        val db = dbHelper.readableDatabase

        val cursor = db.rawQuery(
            """
            SELECT c.id, c.name, c.phone,
                   COALESCE(SUM(CASE WHEN t.type = 'DEBT' THEN t.amount ELSE 0 END), 0) -
                   COALESCE(SUM(CASE WHEN t.type = 'PAYMENT' THEN t.amount ELSE 0 END), 0) as balance,
                   COUNT(t.id) as tx_count
            FROM customers c
            LEFT JOIN transactions t ON c.id = t.customer_id
            WHERE c.category_id = ?
            GROUP BY c.id
            """.trimIndent(),
            arrayOf(categoryId.toString())
        )

        var totalYouHave = 0
        var totalOnYou = 0

        cursor.use {
            while (it.moveToNext()) {
                val id = it.getInt(0)
                val name = it.getString(1) ?: ""
                val phone = it.getString(2) ?: ""
                val balance = it.getInt(3)
                val count = it.getInt(4)

                if (balance > 0) totalYouHave += balance else totalOnYou += (-balance)
                customersList.add(CustomerItem(id, name, phone, balance, count))
            }
        }

        txtTotals.text = "عليك=: $totalOnYou   لك=: $totalYouHave\nمحلي (ريال يمني)"
        adapter.notifyDataSetChanged()
    }

    private fun showAddCustomerDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 30, 40, 10)
        }
        val edtName = EditText(this).apply { hint = "اسم العميل" }
        val edtPhone = EditText(this).apply {
            hint = "رقم الهاتف (مثل: 770000000)"
            inputType = InputType.TYPE_CLASS_PHONE
        }
        layout.addView(edtName)
        layout.addView(edtPhone)

        AlertDialog.Builder(this)
            .setTitle("إضافة عميل جديد")
            .setView(layout)
            .setPositiveButton("حفظ") { _, _ ->
                val name = edtName.text.toString().trim()
                val phone = edtPhone.text.toString().trim()
                if (name.isNotEmpty()) {
                    val db = dbHelper.writableDatabase
                    val values = ContentValues().apply {
                        put("category_id", currentCategoryId ?: 1)
                        put("name", name)
                        put("phone", phone)
                    }
                    db.insert("customers", null, values)
                    loadCustomers()
                }
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun showAddTransactionDialog(customer: CustomerItem) {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_add_transaction, null)
        val dialog = AlertDialog.Builder(this).setView(view).create()

        view.findViewById<TextView>(R.id.dialog_customer_title).text = customer.name
        val edtAmount = view.findViewById<EditText>(R.id.edt_amount)
        val edtNote = view.findViewById<EditText>(R.id.edt_note)
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        view.findViewById<TextView>(R.id.txt_date).text = "التاريخ: $today"

        view.findViewById<Button>(R.id.btn_save_payment).setOnClickListener {
            val amount = edtAmount.text.toString().toIntOrNull() ?: 0
            if (amount > 0) {
                val newBalance = dbHelper.addTransactionAndGetBalance(
                    customer.id,
                    amount,
                    "PAYMENT",
                    edtNote.text.toString(),
                    today
                )
                dialog.dismiss()
                loadCustomers()
                NotificationManager.sendTransactionAlert(
                    this,
                    customer.name,
                    customer.phone,
                    amount,
                    newBalance,
                    "له - تسديد"
                )
            }
        }

        view.findViewById<Button>(R.id.btn_save_debt).setOnClickListener {
            val amount = edtAmount.text.toString().toIntOrNull() ?: 0
            if (amount > 0) {
                val newBalance = dbHelper.addTransactionAndGetBalance(
                    customer.id,
                    amount,
                    "DEBT",
                    edtNote.text.toString(),
                    today
                )
                dialog.dismiss()
                loadCustomers()
                NotificationManager.sendTransactionAlert(
                    this,
                    customer.name,
                    customer.phone,
                    amount,
                    newBalance,
                    "عليه - دين"
                )
            }
        }

        dialog.show()
    }

    private fun showSettingsDialog() {
        val prefs = getSharedPreferences("AppSettings", Context.MODE_PRIVATE)
        val currentMode = prefs.getString("send_mode", "BOTH")
        val options = arrayOf(
            "رسائل نصية (SMS) فقط",
            "رسائل واتساب (WhatsApp) فقط",
            "الاثنين معاً (SMS + WhatsApp)",
            "إيقاف الإرسال التلقائي"
        )
        val values = arrayOf("SMS", "WHATSAPP", "BOTH", "NONE")
        val checkedItem = values.indexOf(currentMode).coerceAtLeast(0)

        AlertDialog.Builder(this)
            .setTitle("إعدادات الإرسال التلقائي للعملاء")
            .setSingleChoiceItems(options, checkedItem) { dialog, which ->
                prefs.edit().putString("send_mode", values[which]).apply()
                Toast.makeText(this, "تم حفظ الإعداد: ${options[which]}", Toast.LENGTH_SHORT).show()
                if (values[which] == "WHATSAPP" || values[which] == "BOTH") {
                    Toast.makeText(this, "تأكد من تفعيل خدمة إمكانية الوصول لضغط زر واتساب آلياً", Toast.LENGTH_LONG).show()
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
                dialog.dismiss()
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }
}

class CustomerAdapter(
    private val list: List<CustomerItem>,
    private val onQuickAddClick: (CustomerItem) -> Unit
) : RecyclerView.Adapter<CustomerAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val btnQuickAdd: ImageView = view.findViewById(R.id.btn_quick_add)
        val txtName: TextView = view.findViewById(R.id.txt_customer_name)
        val txtCount: TextView = view.findViewById(R.id.txt_tx_count)
        val txtBalance: TextView = view.findViewById(R.id.txt_balance)
        val txtArrow: TextView = view.findViewById(R.id.txt_arrow)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_customer, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = list[position]
        holder.txtName.text = item.name
        holder.txtCount.text = item.txCount.toString()
        holder.txtBalance.text = String.format("%,d", abs(item.balance))

        if (item.balance >= 0) {
            holder.txtArrow.text = "▼"
            holder.txtArrow.setTextColor(Color.parseColor("#E53935"))
        } else {
            holder.txtArrow.text = "▲"
            holder.txtArrow.setTextColor(Color.parseColor("#2E7D32"))
        }

        holder.btnQuickAdd.setOnClickListener { onQuickAddClick(item) }
    }

    override fun getItemCount(): Int = list.size
}

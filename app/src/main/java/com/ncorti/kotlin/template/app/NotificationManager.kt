package com.ncorti.kotlin.template.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telephony.SmsManager
import java.net.URLEncoder

object NotificationManager {

    fun sendTransactionAlert(
        context: Context,
        customerName: String,
        phone: String,
        amount: Int,
        totalBalance: Int,
        type: String
    ) {
        val prefs = context.getSharedPreferences("AppSettings", Context.MODE_PRIVATE)
        val mode = prefs.getString("send_mode", "BOTH")

        if (mode == "NONE" || phone.isBlank()) return

        val statusText = if (totalBalance >= 0) "عليكم: $totalBalance ريال يمني" else "لكم: ${-totalBalance} ريال يمني"
        val message = """
            الأخ/ $customerName
            تم قيد ($type) بمبلغ: $amount ريال يمني.
            إجمالي الرصيد المتبقي $statusText
        """.trimIndent()

        if (mode == "SMS" || mode == "BOTH") {
            try {
                val smsManager = context.getSystemService(SmsManager::class.java)
                val parts = smsManager.divideMessage(message)
                smsManager.sendMultipartTextMessage(phone, null, parts, null, null)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        if (mode == "WHATSAPP" || mode == "BOTH") {
            try {
                val cleanPhone = if (phone.startsWith("967")) phone else "967${phone.trimStart('0')}"
                val encodedMsg = URLEncoder.encode(message, "UTF-8")
                val url = "https://whatsapp.com"
                
                WhatsAppAutoService.shouldAutoSend = true
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (e: Exception) {
                WhatsAppAutoService.shouldAutoSend = false
                e.printStackTrace()
            }
        }
    }
}

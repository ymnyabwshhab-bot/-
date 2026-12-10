package com.ncorti.kotlin.template.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class DatabaseHelper(context: Context) : SQLiteOpenHelper(context, "YemeniLedger.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE categories (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT)")
        db.execSQL("INSERT INTO categories (name) VALUES ('ديون البقالة العملاء (محلي)')")

        db.execSQL("""
            CREATE TABLE customers (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                category_id INTEGER,
                name TEXT,
                phone TEXT
            )
        """)

        db.execSQL("""
            CREATE TABLE transactions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                customer_id INTEGER,
                amount INTEGER,
                type TEXT,
                note TEXT,
                date TEXT
            )
        """)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS categories")
        db.execSQL("DROP TABLE IF EXISTS customers")
        db.execSQL("DROP TABLE IF EXISTS transactions")
        onCreate(db)
    }

    fun addTransactionAndGetBalance(customerId: Int, amount: Int, type: String, note: String, date: String): Int {
        val db = this.writableDatabase
        val values = ContentValues().apply {
            put("customer_id", customerId)
            put("amount", amount)
            put("type", type)
            put("note", note)
            put("date", date)
        }
        db.insert("transactions", null, values)

        val cursor = db.rawQuery("""
            SELECT 
                COALESCE(SUM(CASE WHEN type = 'DEBT' THEN amount ELSE 0 END), 0) - 
                COALESCE(SUM(CASE WHEN type = 'PAYMENT' THEN amount ELSE 0 END), 0) 
            FROM transactions WHERE customer_id = ?
        """, arrayOf(customerId.toString()))

        var balance = 0
        if (cursor.moveToFirst()) {
            balance = cursor.getInt(0)
        }
        cursor.close()
        return balance
    }
}

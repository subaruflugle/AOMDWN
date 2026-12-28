package com.aomdwn.browser

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class HistoryDb(context: Context) : SQLiteOpenHelper(context, "history.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE history (_id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT, url TEXT, ts INTEGER)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    fun add(title: String, url: String) {
        if (url.startsWith("about:") || url.startsWith("javascript:")) return
        val cv = ContentValues()
        cv.put("title", title)
        cv.put("url", url)
        cv.put("ts", System.currentTimeMillis())
        writableDatabase.insert("history", null, cv)
    }

    fun all(query: String = ""): List<Triple<Long, String, String>> {
        val out = ArrayList<Triple<Long, String, String>>()
        val sql = if (query.isBlank())
            "SELECT _id, title, url FROM history ORDER BY ts DESC LIMIT 500"
        else
            "SELECT _id, title, url FROM history WHERE title LIKE ? OR url LIKE ? ORDER BY ts DESC LIMIT 500"
        val args = if (query.isBlank()) null else arrayOf("%$query%", "%$query%")
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) out.add(Triple(c.getLong(0), c.getString(1) ?: "", c.getString(2) ?: ""))
        }
        return out
    }

    fun recent(limit: Int): List<Triple<String, String, Long>> {
        val out = ArrayList<Triple<String, String, Long>>()
        readableDatabase.rawQuery("SELECT title, url, ts FROM history ORDER BY ts DESC LIMIT ?", arrayOf(limit.toString())).use { c ->
            while (c.moveToNext()) out.add(Triple(c.getString(0) ?: "", c.getString(1) ?: "", c.getLong(2)))
        }
        return out
    }

    fun clear() { writableDatabase.delete("history", null, null) }
}

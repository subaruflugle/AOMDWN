package com.aomdwn.browser

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

class HistoryActivity : AppCompatActivity() {
    private lateinit var db: HistoryDb
    private lateinit var list: ListView
    private var items: List<Triple<Long, String, String>> = emptyList()
    private val dp = { v: Int -> (v * resources.displayMetrics.density).toInt() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = HistoryDb(this)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setBackgroundColor(Color.parseColor("#0A0C10"))
        col.setPadding(dp(10), dp(10), dp(10), 0)

        val head = TextView(this)
        head.text = getString(R.string.history)
        head.setTextColor(Color.parseColor("#EDF1F6"))
        head.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
        head.setPadding(dp(6), dp(6), dp(6), dp(10))
        col.addView(head)

        val search = EditText(this)
        search.hint = getString(R.string.search_history)
        search.setTextColor(Color.parseColor("#EDF1F6"))
        search.setHintTextColor(Color.parseColor("#6C7683"))
        search.setBackgroundColor(Color.parseColor("#161B22"))
        search.setPadding(dp(12), dp(10), dp(12), dp(10))
        col.addView(search)

        val clear = TextView(this)
        clear.text = getString(R.string.clear_history)
        clear.setTextColor(Color.parseColor("#FF6B6B"))
        clear.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        clear.setPadding(dp(8), dp(12), dp(8), dp(12))
        clear.setOnClickListener {
            AlertDialog.Builder(this).setMessage(getString(R.string.clear_history) + "?")
                .setPositiveButton("OK") { _, _ -> db.clear(); load("") }
                .setNegativeButton(getString(R.string.close), null).show()
        }
        col.addView(clear)

        list = ListView(this)
        col.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(col)

        search.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { load(s.toString()) }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })

        list.setOnItemClickListener { _, _, pos, _ ->
            val url = items.getOrNull(pos)?.third ?: return@setOnItemClickListener
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url), this, MainActivity::class.java))
            finish()
        }
        load("")
    }

    private fun load(q: String) {
        items = db.all(q)
        list.adapter = object : BaseAdapter() {
            override fun getCount() = items.size
            override fun getItem(p: Int) = items[p]
            override fun getItemId(p: Int) = items[p].first
            override fun getView(p: Int, convert: View?, parent: ViewGroup?): View {
                val row = LinearLayout(this@HistoryActivity)
                row.orientation = LinearLayout.VERTICAL
                row.setPadding(dp(10), dp(10), dp(10), dp(10))
                val t = TextView(this@HistoryActivity)
                t.text = items[p].second.ifBlank { items[p].third }
                t.setTextColor(Color.parseColor("#EDF1F6"))
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                t.maxLines = 1
                val u = TextView(this@HistoryActivity)
                u.text = items[p].third
                u.setTextColor(Color.parseColor("#8B95A1"))
                u.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                u.maxLines = 1
                row.addView(t); row.addView(u)
                return row
            }
        }
        if (items.isEmpty()) list.visibility = View.GONE else list.visibility = View.VISIBLE
    }
}

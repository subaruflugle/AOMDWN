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

class HistoryActivity : BaseActivity() {
    private lateinit var db: HistoryDb
    private lateinit var list: ListView
    private var items: List<Triple<Long, String, String>> = emptyList()
    private val dp = { v: Int -> (v * resources.displayMetrics.density).toInt() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = HistoryDb(this)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setBackgroundColor(Pal.bg(this))
        col.setPadding(dp(10), dp(10), dp(10), 0)

        col.addView(Ui.header(this, getString(R.string.history), getString(R.string.back)) { finish() })

        val search = EditText(this)
        search.hint = getString(R.string.search_history)
        search.setTextColor(Pal.text(this))
        search.setHintTextColor(Pal.muted(this))
        search.setBackground(android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.RECTANGLE
            cornerRadius = dp(14).toFloat()
            setColor(Pal.surface(this@HistoryActivity))
            setStroke(dp(1), Pal.line(this@HistoryActivity))
        })
        search.setPadding(dp(14), dp(11), dp(14), dp(11))
        col.addView(search)

        val clear = TextView(this)
        clear.text = getString(R.string.clear_history)
        clear.setTextColor(Pal.accent(this))
        clear.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        clear.setPadding(dp(8), dp(12), dp(8), dp(12))
        clear.setOnClickListener {
            Dlg.message(this, getString(R.string.clear_history), getString(R.string.clear_history) + "?",
                "OK", getString(R.string.close)) { db.clear(); load("") }
        }
        col.addView(clear)

        list = ListView(this)
        list.divider = null
        list.dividerHeight = 0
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
                val wrap = LinearLayout(this@HistoryActivity)
                wrap.setPadding(0, 0, 0, dp(6))
                val row = Ui.card(this@HistoryActivity)
                row.setPadding(dp(14), dp(12), dp(14), dp(12))
                wrap.addView(row, LinearLayout.LayoutParams(-1, -2))
                val t = TextView(this@HistoryActivity)
                t.text = items[p].second.ifBlank { items[p].third }
                t.setTextColor(Pal.text(this@HistoryActivity))
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                t.maxLines = 1
                val u = TextView(this@HistoryActivity)
                u.text = items[p].third
                u.setTextColor(Pal.muted(this@HistoryActivity))
                u.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                u.maxLines = 1
                row.addView(t); row.addView(u)
                return wrap
            }
        }
        if (items.isEmpty()) list.visibility = View.GONE else list.visibility = View.VISIBLE
    }
}

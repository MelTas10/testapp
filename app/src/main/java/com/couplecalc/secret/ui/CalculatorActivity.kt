package com.couplecalc.secret.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.couplecalc.secret.databinding.ActivityCalculatorBinding
import com.couplecalc.secret.prefs.Prefs
import net.objecthunter.exp4j.ExpressionBuilder

class CalculatorActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCalculatorBinding
    private val expr = StringBuilder()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCalculatorBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.tvDisplay.setOnLongClickListener {
            openMessenger()
            true
        }

        val keyBg = ContextCompat.getColor(this, com.couplecalc.secret.R.color.calc_key)
        binding.apply {
            listOf(btn0, btn1, btn2, btn3, btn4, btn5, btn6, btn7, btn8, btn9).forEach { b ->
                b.setBackgroundColor(keyBg)
                b.setOnClickListener { v ->
                    appendChar((v as com.google.android.material.button.MaterialButton).text.toString())
                }
            }
            btnDot.setBackgroundColor(keyBg)
            btnDot.setOnClickListener { appendChar(".") }
            btnAdd.setOnClickListener { appendOperator("+") }
            btnSub.setOnClickListener { appendOperator("−") }
            btnMul.setOnClickListener { appendOperator("×") }
            btnDiv.setOnClickListener { appendOperator("÷") }
            btnC.setOnClickListener { expr.clear(); refresh() }
            btnCe.setOnClickListener {
                if (expr.isNotEmpty()) expr.deleteAt(expr.lastIndex)
                refresh()
            }
            btnPercent.setOnClickListener { applyPercent() }
            btnEq.setOnClickListener { evaluate() }
            refresh()
        }
    }

    private fun appendChar(s: String) {
        if (s == "." && expr.contains('.') && !trailingAllowsDecimal()) return
        if (expr.toString() == "0" && s != "." && s != "0") expr.clear()
        if (expr.toString() == "0" && s == "0") return
        expr.append(s)
        refresh()
    }

    private fun trailingAllowsDecimal(): Boolean {
        val str = expr.toString()
        val last = maxOf(
            str.lastIndexOf('+'),
            str.lastIndexOf('−'),
            str.lastIndexOf('×'),
            str.lastIndexOf('÷'),
        )
        val tail = if (last < 0) str else str.substring(last + 1)
        return !tail.contains('.')
    }

    private fun appendOperator(op: String) {
        if (expr.isEmpty() && op == "−") {
            expr.append('−')
            refresh()
            return
        }
        if (expr.isEmpty()) return
        val last = expr.last()
        if (last == '+' || last == '−' || last == '×' || last == '÷') {
            expr.deleteAt(expr.lastIndex)
        }
        expr.append(op)
        refresh()
    }

    private fun normalize(s: String): String =
        s.replace('×', '*').replace('÷', '/').replace('−', '-')

    private fun evaluate() {
        if (expr.isEmpty()) return
        try {
            val raw = normalize(expr.toString()).trimEnd('+', '-', '*', '/')
            val value = ExpressionBuilder(raw).build().evaluate()
            expr.clear()
            expr.append(formatNumber(value))
            refresh()
        } catch (e: Exception) {
            Toast.makeText(this, "Ошибка", Toast.LENGTH_SHORT).show()
        }
    }

    private fun applyPercent() {
        if (expr.isEmpty()) return
        try {
            val raw = normalize(expr.toString()).trimEnd('+', '-', '*', '/')
            val value = ExpressionBuilder(raw).build().evaluate()
            expr.clear()
            expr.append(formatNumber(value / 100.0))
            refresh()
        } catch (_: Exception) {
            Toast.makeText(this, "Ошибка", Toast.LENGTH_SHORT).show()
        }
    }

    private fun formatNumber(v: Double): String {
        if (v.isNaN() || v.isInfinite()) return "0"
        return if (kotlin.math.abs(v - v.toLong()) < 1e-9) v.toLong().toString() else "%.8f".format(v).trimEnd('0').trimEnd('.')
    }

    private fun refresh() {
        binding.tvDisplay.text = if (expr.isEmpty()) getString(com.couplecalc.secret.R.string.zero_digit) else expr.toString()
    }

    private fun openMessenger() {
        val i = if (Prefs.pairRaw(this).isNullOrBlank()) {
            Intent(this, PairSetupActivity::class.java)
        } else {
            Intent(this, ChatActivity::class.java)
        }
        startActivity(i)
    }
}

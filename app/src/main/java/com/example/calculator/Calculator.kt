package com.example.calculator

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

private fun format(v: Double): String =
    if (v % 1.0 == 0.0 && abs(v) < 1e15) v.toLong().toString() else v.toString()

private fun compute(a: Double, b: Double, op: String): String? = when (op) {
    "+" -> format(a + b)
    "−" -> format(a - b)
    "×" -> format(a * b)
    "÷" -> if (b == 0.0) null else format(a / b)
    else -> null
}

@Composable
fun CalculatorScreen(isSecret: (String) -> Boolean, onOpenVault: () -> Unit) {
    var display by remember { mutableStateOf("0") }
    var first by remember { mutableStateOf<Double?>(null) }
    var op by remember { mutableStateOf<String?>(null) }
    var newInput by remember { mutableStateOf(true) }

    fun onDigit(d: String) {
        display = if (newInput || display == "0") d else display + d
        newInput = false
    }

    fun onDot() {
        if (newInput) {
            display = "0."
            newInput = false
        } else if (!display.contains(".")) {
            display += "."
        }
    }

    fun onOperator(symbol: String) {
        val current = display.toDoubleOrNull() ?: return
        val a = first
        val o = op
        if (a != null && o != null && !newInput) {
            val result = compute(a, current, o)
            if (result == null) {
                display = "Error"
                first = null
                op = null
                newInput = true
                return
            }
            display = result
            first = result.toDouble()
        } else {
            first = current
        }
        op = symbol
        newInput = true
    }

    fun onClear() {
        display = "0"
        first = null
        op = null
        newInput = true
    }

    fun onEquals() {
        // Secret code typed on its own + "=" opens the vault.
        if (op == null && display.length >= 4 && display.all { it.isDigit() } && isSecret(display)) {
            onClear()
            onOpenVault()
            return
        }
        val a = first ?: return
        val o = op ?: return
        val b = display.toDoubleOrNull() ?: return
        display = compute(a, b, o) ?: "Error"
        first = null
        op = null
        newInput = true
    }

    fun onBackspace() {
        display = if (!newInput && display.length > 1) display.dropLast(1) else "0"
        if (display == "0") newInput = true
    }

    fun onSign() {
        val v = display.toDoubleOrNull() ?: return
        if (v != 0.0) display = if (display.startsWith("-")) display.drop(1) else "-$display"
    }

    fun onPercent() {
        val v = display.toDoubleOrNull() ?: return
        display = format(v / 100)
        newInput = true
    }

    val dark = Color(0xFF333333)
    val gray = Color(0xFF555555)
    val orange = Color(0xFFFF9500)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(16.dp),
        verticalArrangement = Arrangement.Bottom
    ) {
        Text(
            text = display,
            color = Color.White,
            fontSize = 64.sp,
            maxLines = 1,
            textAlign = TextAlign.End,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 24.dp)
        )

        ButtonRow {
            CalcButton("C", gray) { onClear() }
            CalcButton("⌫", gray) { onBackspace() }
            CalcButton("%", gray) { onPercent() }
            CalcButton("÷", orange) { onOperator("÷") }
        }
        ButtonRow {
            CalcButton("7", dark) { onDigit("7") }
            CalcButton("8", dark) { onDigit("8") }
            CalcButton("9", dark) { onDigit("9") }
            CalcButton("×", orange) { onOperator("×") }
        }
        ButtonRow {
            CalcButton("4", dark) { onDigit("4") }
            CalcButton("5", dark) { onDigit("5") }
            CalcButton("6", dark) { onDigit("6") }
            CalcButton("−", orange) { onOperator("−") }
        }
        ButtonRow {
            CalcButton("1", dark) { onDigit("1") }
            CalcButton("2", dark) { onDigit("2") }
            CalcButton("3", dark) { onDigit("3") }
            CalcButton("+", orange) { onOperator("+") }
        }
        ButtonRow {
            CalcButton("±", dark) { onSign() }
            CalcButton("0", dark) { onDigit("0") }
            CalcButton(".", dark) { onDot() }
            CalcButton("=", orange) { onEquals() }
        }
    }
}

@Composable
fun ButtonRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}

@Composable
fun RowScope.CalcButton(label: String, color: Color, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .weight(1f)
            .aspectRatio(1f)
            .clip(CircleShape)
            .background(color)
            .clickable { onClick() }
    ) {
        Text(text = label, color = Color.White, fontSize = 30.sp)
    }
}

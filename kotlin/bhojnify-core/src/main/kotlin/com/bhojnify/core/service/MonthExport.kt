package com.bhojnify.core.service

import com.bhojnify.core.model.MessState

/** Month-end ledger as CSV (opens in Excel / Google Sheets). Pure so it can be unit-tested. */
object MonthExport {
    fun csv(state: MessState, yearMonth: String): String {
        val customers = state.customers.associateBy { it.id }
        val payments = state.payments.filter { it.date.startsWith(yearMonth) }.sortedBy { it.date }
        val expenses = state.expenses.filter { it.date.startsWith(yearMonth) }.sortedBy { it.date }
        val income = payments.sumOf { it.amount }
        val spend = expenses.sumOf { it.amount }
        return buildString {
            appendLine(row("Type", "Date", "Customer / Category", "Method", "Note", "Amount"))
            payments.forEach { p ->
                appendLine(row("Payment", p.date, p.customerId?.let { customers[it]?.name } ?: "", p.method, p.note, money(p.amount)))
            }
            expenses.forEach { e ->
                appendLine(row("Expense", e.date, e.category, "", e.note, money(-e.amount)))
            }
            appendLine()
            appendLine(row("Total income", "", "", "", "", money(income)))
            appendLine(row("Total expenses", "", "", "", "", money(spend)))
            appendLine(row("Net", "", "", "", "", money(income - spend)))
        }
    }

    private fun money(value: Double) = String.format(java.util.Locale.US, "%.2f", value)

    /** RFC 4180 quoting; also neutralises spreadsheet formula injection (=, +, -, @ at the start of text). */
    private fun row(vararg cells: String) = cells.joinToString(",") { cell ->
        val safe = if (cell.isNotEmpty() && cell[0] in "=+@" ) "'$cell" else cell
        if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }
}

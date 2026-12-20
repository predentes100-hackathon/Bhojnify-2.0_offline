package com.bhojnify.core.state

import com.bhojnify.core.model.Meal
import com.bhojnify.core.repository.InMemoryMessRepository
import com.bhojnify.core.service.MonthExport
import com.bhojnify.core.service.DateUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class EditUndoAndExportTest {
    private lateinit var m: MessStateManager
    private val s get() = m.state.value

    @BeforeEach
    fun setup() {
        m = MessStateManager(InMemoryMessRepository(), TestScope(UnconfinedTestDispatcher()))
    }

    @Test
    fun `expense edit, delete and undo`() {
        m.addExpense("Gas", 900.0, "cylinder")
        val e = s.expenses.first()
        m.updateExpense(e.copy(amount = 950.0, category = "Fuel"))
        assertEquals(950.0, s.expenses.first().amount)
        assertTrue("Fuel" in s.expenseCategories)
        m.updateExpense(e.copy(amount = -1.0))
        assertEquals(950.0, s.expenses.first().amount, "invalid edits are ignored")
        m.deleteExpense(e.id)
        assertTrue(s.expenses.isEmpty())
        m.restoreExpense(e)
        assertEquals(listOf(e), s.expenses)
    }

    @Test
    fun `inventory adjust never goes negative and remove can be undone`() {
        m.addInventory("Rice", 5.0, "kg", 2.0)
        val item = s.inventory.first()
        m.adjustInventory(item.id, -8.0)
        assertEquals(0.0, s.inventory.first().quantity)
        m.adjustInventory(item.id, 2.5)
        assertEquals(2.5, s.inventory.first().quantity)
        val snapshot = s.inventory.first()
        m.removeInventory(item.id)
        m.restoreInventory(snapshot)
        assertEquals(listOf(snapshot), s.inventory)
    }

    @Test
    fun `staff and menu edit delete undo`() {
        m.addStaff("Ravi", "Cook", "9", 12000.0)
        val st = s.staff.first()
        m.updateStaff(st.copy(salary = 13000.0))
        assertEquals(13000.0, s.staff.first().salary)
        m.deleteStaff(st.id); m.restoreStaff(st)
        assertEquals(st.id, s.staff.single().id)

        m.addMenu("Monday", Meal.LUNCH, "Dal", "")
        val menu = s.menus.first()
        m.updateMenu(menu.copy(dish = "Dal Tadka"))
        assertEquals("Dal Tadka", s.menus.first().dish)
        m.deleteMenu(menu.id); m.restoreMenu(menu)
        assertEquals(1, s.menus.size)
    }

    @Test
    fun `month csv contains only that month, totals, and escapes text`() {
        m.addPayment(1500.0, "UPI", "Fees, Sept \"advance\"")
        m.addExpense("Gas", 900.0, "=HYPERLINK(\"x\")")
        val month = DateUtils.currentYearMonth()
        val csv = MonthExport.csv(s, month)
        assertTrue(csv.contains("\"Fees, Sept \"\"advance\"\"\""))
        assertTrue(csv.contains("'=HYPERLINK"), "formula injection neutralised")
        assertTrue(csv.contains("Net,,,,,600.00"))
        assertEquals("Type,Date,Customer / Category,Method,Note,Amount", MonthExport.csv(s, "1999-01").lineSequence().first())
        assertTrue(!MonthExport.csv(s, "1999-01").contains("Payment,"))
    }
}

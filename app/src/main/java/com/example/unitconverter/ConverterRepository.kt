package com.example.unitconverter

import android.content.Context
import org.json.JSONArray

enum class Category(val title: String) {
    LENGTH("Длина"),
    WEIGHT("Вес"),
    CURRENCY("Валюта"),
    TEMPERATURE("Температура")
}

data class UnitItem(
    val code: String,
    val name: String,
    val defaultFactor: Double,
    var factorToBase: Double = defaultFactor
) {
    override fun toString(): String = "$name ($code)"
}

class ConverterRepository(context: Context) {

    private val prefs = context.getSharedPreferences("converter_prefs", Context.MODE_PRIVATE)

    private val unitsByCategory: Map<Category, List<UnitItem>> = mapOf(
        Category.LENGTH to listOf(
            UnitItem("мм", "Миллиметр", 0.001),
            UnitItem("см", "Сантиметр", 0.01),
            UnitItem("м", "Метр", 1.0),
            UnitItem("км", "Километр", 1000.0),
            UnitItem("in", "Дюйм", 0.0254),
            UnitItem("ft", "Фут", 0.3048),
            UnitItem("mi", "Миля", 1609.344)
        ),
        Category.WEIGHT to listOf(
            UnitItem("мг", "Миллиграмм", 0.000001),
            UnitItem("г", "Грамм", 0.001),
            UnitItem("кг", "Килограмм", 1.0),
            UnitItem("т", "Тонна", 1000.0),
            UnitItem("lb", "Фунт", 0.45359237),
            UnitItem("oz", "Унция", 0.0283495231)
        ),
        Category.CURRENCY to listOf(
            UnitItem("RUB", "Российский рубль", 1.0),
            UnitItem("USD", "Доллар США", 95.0),
            UnitItem("EUR", "Евро", 103.0),
            UnitItem("CNY", "Китайский юань", 13.2),
            UnitItem("JPY", "Японская иена", 0.63)
        ),
        Category.TEMPERATURE to listOf(
            UnitItem("°C", "Цельсий", 1.0),
            UnitItem("°F", "Фаренгейт", 1.0),
            UnitItem("K", "Кельвин", 1.0)
        )
    )

    init {
        loadSavedFactors()
    }

    fun getUnits(category: Category): List<UnitItem> {
        return unitsByCategory[category].orEmpty()
    }

    fun convert(category: Category, value: Double, from: UnitItem, to: UnitItem): Double {
        if (category == Category.TEMPERATURE) {
            return convertTemperature(value, from.code, to.code)
        }
        return value * from.factorToBase / to.factorToBase
    }

    private fun convertTemperature(value: Double, fromCode: String, toCode: String): Double {
        val celsius = when (fromCode) {
            "°F" -> (value - 32.0) * 5.0 / 9.0
            "K" -> value - 273.15
            else -> value
        }
        return when (toCode) {
            "°F" -> celsius * 9.0 / 5.0 + 32.0
            "K" -> celsius + 273.15
            else -> celsius
        }
    }

    fun updateFactor(unit: UnitItem, newFactor: Double) {
        if (newFactor <= 0.0) return
        unit.factorToBase = newFactor
        prefs.edit().putString("factor_${unit.code}", newFactor.toString()).apply()
    }

    fun resetFactors(category: Category) {
        val editor = prefs.edit()
        getUnits(category).forEach { unit ->
            unit.factorToBase = unit.defaultFactor
            editor.remove("factor_${unit.code}")
        }
        editor.apply()
    }

    private fun loadSavedFactors() {
        unitsByCategory.values.flatten().forEach { unit ->
            val saved = prefs.getString("factor_${unit.code}", null)?.toDoubleOrNull()
            if (saved != null && saved > 0.0) {
                unit.factorToBase = saved
            }
        }
    }

    fun getHistory(): MutableList<String> {
        val json = prefs.getString("history_list", "[]") ?: "[]"
        val array = JSONArray(json)
        val result = mutableListOf<String>()
        for (i in 0 until array.length()) {
            result.add(array.getString(i))
        }
        return result
    }

    fun addHistoryItem(entry: String) {
        val history = getHistory()
        history.add(0, entry)
        val trimmed = history.take(50)
        val array = JSONArray()
        trimmed.forEach { array.put(it) }
        prefs.edit().putString("history_list", array.toString()).apply()
    }

    fun clearHistory() {
        prefs.edit().remove("history_list").apply()
    }
}

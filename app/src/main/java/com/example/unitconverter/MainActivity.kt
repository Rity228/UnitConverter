package com.example.unitconverter

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import java.math.BigDecimal
import java.math.RoundingMode

class MainActivity : AppCompatActivity() {

    private lateinit var repository: ConverterRepository

    private lateinit var spinnerCategory: Spinner
    private lateinit var spinnerFrom: Spinner
    private lateinit var spinnerTo: Spinner
    private lateinit var editValue: EditText
    private lateinit var textResult: TextView
    private lateinit var listHistory: ListView
    private lateinit var btnEditRates: Button

    private var currentCategory: Category = Category.LENGTH
    private var currentUnits: List<UnitItem> = emptyList()
    private var lastFormattedResult: String = ""
    private var lastHistoryLine: String = ""

    private lateinit var historyAdapter: ArrayAdapter<String>
    private val historyItems = mutableListOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        repository = ConverterRepository(this)

        spinnerCategory = findViewById(R.id.spinnerCategory)
        spinnerFrom = findViewById(R.id.spinnerFrom)
        spinnerTo = findViewById(R.id.spinnerTo)
        editValue = findViewById(R.id.editValue)
        textResult = findViewById(R.id.textResult)
        listHistory = findViewById(R.id.listHistory)
        btnEditRates = findViewById(R.id.btnEditRates)

        val btnSwap: Button = findViewById(R.id.btnSwap)
        val btnSaveHistory: Button = findViewById(R.id.btnSaveHistory)
        val btnCopy: Button = findViewById(R.id.btnCopy)
        val btnClearHistory: Button = findViewById(R.id.btnClearHistory)

        setupCategorySpinner()
        setupHistoryList()
        setupListeners(btnSwap, btnSaveHistory, btnCopy, btnClearHistory)
    }

    private fun setupCategorySpinner() {
        val categories = Category.entries.map { it.title }
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, categories)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerCategory.adapter = adapter

        spinnerCategory.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                currentCategory = Category.entries[position]
                loadUnitsForCategory(currentCategory)
                btnEditRates.isEnabled = currentCategory != Category.TEMPERATURE
                recalculate()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
    }

    private fun loadUnitsForCategory(category: Category) {
        currentUnits = repository.getUnits(category)
        val unitAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, currentUnits)
        unitAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)

        spinnerFrom.adapter = unitAdapter
        spinnerTo.adapter = unitAdapter

        if (category == Category.LENGTH && currentUnits.size > 2) {
            spinnerFrom.setSelection(1)
            spinnerTo.setSelection(2)
        } else if (currentUnits.size > 1) {
            spinnerFrom.setSelection(0)
            spinnerTo.setSelection(1)
        }
    }

    private fun setupHistoryList() {
        historyItems.clear()
        historyItems.addAll(repository.getHistory())
        historyAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, historyItems)
        listHistory.adapter = historyAdapter

        listHistory.setOnItemClickListener { _, _, position, _ ->
            copyToClipboard(historyItems[position])
            Toast.makeText(this, "Запись скопирована", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupListeners(
        btnSwap: Button,
        btnSaveHistory: Button,
        btnCopy: Button,
        btnClearHistory: Button
    ) {
        editValue.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = recalculate()
            override fun afterTextChanged(s: Editable?) = Unit
        })

        val unitListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                recalculate()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
        spinnerFrom.onItemSelectedListener = unitListener
        spinnerTo.onItemSelectedListener = unitListener

        btnSwap.setOnClickListener {
            val fromPos = spinnerFrom.selectedItemPosition
            val toPos = spinnerTo.selectedItemPosition
            spinnerFrom.setSelection(toPos)
            spinnerTo.setSelection(fromPos)
            recalculate()
        }

        btnSaveHistory.setOnClickListener {
            if (lastHistoryLine.isBlank()) {
                Toast.makeText(this, "Сначала введите число", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            repository.addHistoryItem(lastHistoryLine)
            refreshHistory()
        }

        btnCopy.setOnClickListener {
            if (lastFormattedResult.isBlank()) {
                Toast.makeText(this, "Нет результата для копирования", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            copyToClipboard(lastFormattedResult)
            Toast.makeText(this, "Скопировано: $lastFormattedResult", Toast.LENGTH_SHORT).show()
        }

        btnEditRates.setOnClickListener {
            showEditFactorsDialog()
        }

        btnClearHistory.setOnClickListener {
            repository.clearHistory()
            refreshHistory()
        }
    }

    private fun recalculate() {
        val raw = editValue.text.toString().replace(',', '.').trim()
        val input = raw.toDoubleOrNull()

        if (input == null || currentUnits.isEmpty()) {
            textResult.text = "Результат: —"
            lastFormattedResult = ""
            lastHistoryLine = ""
            return
        }

        val fromUnit = currentUnits[spinnerFrom.selectedItemPosition]
        val toUnit = currentUnits[spinnerTo.selectedItemPosition]

        val converted = repository.convert(currentCategory, input, fromUnit, toUnit)
        val formattedInput = formatNumber(input)
        val formattedOutput = formatNumber(converted)

        lastFormattedResult = "$formattedOutput ${toUnit.code}"
        lastHistoryLine = "${currentCategory.title}: $formattedInput ${fromUnit.code} → $formattedOutput ${toUnit.code}"
        textResult.text = lastFormattedResult
    }

    private fun formatNumber(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return "Ошибка"
        return BigDecimal.valueOf(value)
            .setScale(6, RoundingMode.HALF_UP)
            .stripTrailingZeros()
            .toPlainString()
    }

    private fun showEditFactorsDialog() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 10)
        }

        val inputs = mutableListOf<Pair<UnitItem, EditText>>()

        currentUnits.forEach { unit ->
            val label = TextView(this).apply {
                text = "${unit.name} (${unit.code}) — коэффициент к базе:"
            }
            val field = EditText(this).apply {
                inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                setText(formatNumber(unit.factorToBase))
            }
            container.addView(label)
            container.addView(field)
            inputs.add(unit to field)
        }

        val scrollView = ScrollView(this).apply { addView(container) }

        AlertDialog.Builder(this)
            .setTitle("Коэффициенты: ${currentCategory.title}")
            .setView(scrollView)
            .setPositiveButton("Сохранить") { _, _ ->
                inputs.forEach { (unit, field) ->
                    val newVal = field.text.toString().replace(',', '.').toDoubleOrNull()
                    if (newVal != null && newVal > 0.0) {
                        repository.updateFactor(unit, newVal)
                    }
                }
                recalculate()
                Toast.makeText(this, "Сохранено", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("Сбросить") { _, _ ->
                repository.resetFactors(currentCategory)
                recalculate()
                Toast.makeText(this, "Сброшено по умолчанию", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun refreshHistory() {
        historyItems.clear()
        historyItems.addAll(repository.getHistory())
        historyAdapter.notifyDataSetChanged()
    }

    private fun copyToClipboard(text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Converter", text))
    }
}

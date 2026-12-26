package app.svitlograf

import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.text.InputFilter
import android.view.FrameMetrics
import android.view.View
import android.view.Window
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.concurrent.Executors

internal class FrameSample(private val home: HomeActivity) {
    private val handler = Handler(Looper.getMainLooper())
    private val started = Diagnostics.clock()
    private val cpu = Process.getElapsedCpuTime()
    private val budget = (1e9 / (home.window.decorView.display?.refreshRate ?: 60f).coerceIn(30f, 240f)).toLong()
    private var frames = 0
    private var slow = 0
    private var missed = 0
    private val listener = Window.OnFrameMetricsAvailableListener { _, metrics, dropped ->
        val deadline = if (Build.VERSION.SDK_INT >= 31) metrics.getMetric(FrameMetrics.DEADLINE) else -1
        val duration = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
        if (duration > 0) {
            frames++
            if (duration > (if (deadline > 0) deadline else budget)) slow++
        }
        missed += dropped
    }
    private val stop = Runnable {
        finish()
        Toast.makeText(home, R.string.diag_finished, Toast.LENGTH_LONG).show()
    }

    fun start() {
        home.diagnosticSample?.finish()
        home.window.addOnFrameMetricsAvailableListener(listener, handler)
        home.diagnosticSample = this
        handler.postDelayed(stop, 30_000L)
    }

    fun finish() {
        if (home.diagnosticSample !== this) return
        home.diagnosticSample = null
        handler.removeCallbacks(stop)
        home.window.removeOnFrameMetricsAvailableListener(listener)
        Diagnostics.event(home, Diagnostics.Stage.PERFORMANCE,
            if (frames > 0) Diagnostics.Code.OK else Diagnostics.Code.NO_DATA, start = started,
            value = Process.getElapsedCpuTime() - cpu, frames = frames, slow = slow, dropped = missed)
    }
}

internal object ProblemReport {
    private val background = Executors.newSingleThreadExecutor()
    private val kinds = ReportPayload.kinds

    internal fun compose(kind: Int, note: String, diagnostics: String?): String = listOfNotNull(
        "Svitlograf / " + kinds.getOrElse(kind) { "other" },
        note.trim().take(1000).takeIf { it.isNotEmpty() },
        diagnostics
    ).joinToString("\n\n")

    private const val MAIL = "viodance@gmail.com"

    private fun removal(home: HomeActivity) = with(home) {
        val text = TextView(home).apply {
            text = getString(R.string.report_removal_info, MAIL)
            setTextIsSelectable(true)
            val pad = (22 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, pad / 2)
        }
        val info = MaterialAlertDialogBuilder(home)
            .setTitle(R.string.report_removal)
            .setView(ScrollView(home).apply { addView(text) })
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.report_email, null)
            .show()
        info.getButton(-1).setOnClickListener {
            // No report body, identifiers, saved address or diagnostics in this draft.
            val draft = android.content.Intent(android.content.Intent.ACTION_SENDTO,
                android.net.Uri.parse("mailto:$MAIL"))
                .putExtra(android.content.Intent.EXTRA_SUBJECT, getString(R.string.report_subject))
                .putExtra(android.content.Intent.EXTRA_TEXT, getString(R.string.report_request))
            runCatching { startActivity(draft) }.onFailure {
                Toast.makeText(home, R.string.report_manual, Toast.LENGTH_LONG).show()
            }
        }
    }

    fun open(home: HomeActivity, changed: () -> Unit) = with(home) {
        diagnosticSample?.finish()
        val density = resources.displayMetrics.density
        fun dp(n: Int) = (density * n).toInt()
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(6), dp(22), dp(8))
        }
        fun add(v: View) = layout.addView(v, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
        fun label(id: Int) = TextView(this).apply { setText(id); textSize = 14f }
        val crash = AppLog.hasCrash(this)
        val category = Spinner(this).apply {
            minimumHeight = dp(48)
            contentDescription = getString(R.string.diag_category)
            adapter = ArrayAdapter.createFromResource(home, R.array.diag_categories, R.layout.item_report_category)
            if (crash) setSelection(kinds.indexOf("crash"))
        }
        val note = EditText(this).apply {
            setHint(R.string.diag_note)
            setSingleLine(false)
            minLines = 3
            maxLines = 6
            gravity = android.view.Gravity.TOP
            filters = arrayOf(InputFilter.LengthFilter(1000))
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        }
        val include = CheckBox(this).apply { setText(R.string.diag_attach); isChecked = true }
        val profile = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            setText(R.string.diag_measure)
        }
        add(label(R.string.diag_category))
        add(category)
        add(note)
        add(label(if (CloudReports.available) R.string.cloud_privacy else R.string.diag_privacy))
        add(include)
        add(profile)
        add(label(R.string.diag_measure_info))
        if (CloudReports.available) {
            val opt = com.google.android.material.materialswitch.MaterialSwitch(home).apply {
                setText(R.string.cloud_monitor)
                isChecked = CloudReports.enabled(home)
                minHeight = dp(52)
            }
            opt.setOnClickListener {
                val desired = opt.isChecked
                opt.isChecked = !desired
                fun change() {
                    if (!CloudReports.enable(applicationContext, desired)) {
                        Toast.makeText(home, R.string.cloud_settings_error, Toast.LENGTH_LONG).show()
                    }
                    opt.isChecked = CloudReports.enabled(home)
                }
                if (!desired) change() else MaterialAlertDialogBuilder(home)
                    .setTitle(R.string.cloud_monitor)
                    .setMessage(R.string.cloud_consent)
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.cloud_accept) { _, _ -> change() }
                    .show()
            }
            add(opt)
            add(label(R.string.cloud_optional))
        }
        add(MaterialButton(home, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            setText(R.string.report_removal)
            setOnClickListener { removal(home) }
        })
        val builder = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.v2_log_send)
            .setView(ScrollView(this).apply { addView(layout) })
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.diag_preview, null)
        if (crash) builder.setNeutralButton(R.string.log_dismiss) { _, _ ->
            AppLog.clearCrashFlag(home)
            changed()
        }
        val dialog = builder.show()
        note.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(text: android.text.Editable?) { profile.isEnabled = text.isNullOrBlank() }
        })
        profile.setOnClickListener {
            dialog.dismiss()
            FrameSample(home).start()
            Toast.makeText(home, R.string.diag_started, Toast.LENGTH_LONG).show()
        }
        val preview = dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE)
        preview.setOnClickListener {
            val attach = include.isChecked
            val kind = category.selectedItemPosition
            val message = note.text.toString()
            if (!attach && message.isBlank()) {
                note.error = getString(R.string.diag_empty)
                return@setOnClickListener
            }
            preview.isEnabled = false
            background.execute {
                val data = if (attach) runCatching { AppLog.buildReport(applicationContext) }.getOrNull() else null
                runOnUiThread {
                    if (isDestroyed || isFinishing || !dialog.isShowing) return@runOnUiThread
                    preview.isEnabled = true
                    if (attach && data == null) {
                        Toast.makeText(home, R.string.diag_error, Toast.LENGTH_LONG).show()
                        return@runOnUiThread
                    }
                    val text = compose(kind, message, data)
                    val sample = TextView(home).apply {
                        this.text = text
                        setTextIsSelectable(true)
                        textSize = 13f
                        setPadding(dp(20), dp(12), dp(20), dp(12))
                    }
                    val review = MaterialAlertDialogBuilder(home)
                        .setTitle(R.string.diag_preview)
                        .setView(ScrollView(home).apply { addView(sample) })
                        .setNegativeButton(R.string.diag_edit, null)
                        .setNeutralButton(R.string.diag_share) { _, _ ->
                            runCatching { AppLog.share(home, text) }
                                .onFailure { Toast.makeText(home, R.string.diag_error, Toast.LENGTH_LONG).show() }
                        }
                    if (CloudReports.available) review.setPositiveButton(R.string.cloud_send, null)
                    val confirm = review.show()
                    if (CloudReports.available) {
                        val send = confirm.getButton(-1)
                        send.setOnClickListener {
                            send.isEnabled = false
                            send.setText(R.string.cloud_sending)
                            confirm.getButton(-2).isEnabled = false
                            confirm.getButton(-3).isEnabled = false
                            confirm.setCancelable(false)
                            background.execute {
                                val status = runCatching { CloudReports.send(applicationContext, kind, text) }.getOrDefault(0)
                                runOnUiThread result@{
                                    if (isDestroyed || isFinishing || !confirm.isShowing) return@result
                                    if (status == 200) {
                                        confirm.dismiss()
                                        dialog.dismiss()
                                        Toast.makeText(home, R.string.cloud_sent, Toast.LENGTH_LONG).show()
                                    } else {
                                        send.isEnabled = true
                                        send.setText(R.string.cloud_send)
                                        confirm.getButton(-2).isEnabled = true
                                        confirm.getButton(-3).isEnabled = true
                                        confirm.setCancelable(true)
                                        Toast.makeText(home, if (status == 403) R.string.cloud_denied else R.string.cloud_failed, Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Unit
    }
}

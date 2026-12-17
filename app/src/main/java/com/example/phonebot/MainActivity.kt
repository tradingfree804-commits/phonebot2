package com.example.phonebot

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class MainActivity : AppCompatActivity() {

    private val scope = MainScope()
    private lateinit var input: EditText
    private lateinit var status: TextView

    private val voice = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { r ->
        val list = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        if (!list.isNullOrEmpty()) input.setText(list[0])
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(48, 48, 48, 48)

        input = EditText(this)
        input.hint = "Kaam likhein, jaise: WhatsApp kholo"
        input.minLines = 2

        status = TextView(this)
        status.text = "Tayyar."
        status.textSize = 16f

        val btnAccess = Button(this)
        btnAccess.text = "1. Accessibility on karein"
        btnAccess.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        val btnMic = Button(this)
        btnMic.text = "Bol kar likhein (Mic)"
        btnMic.setOnClickListener {
            val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            i.putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            try {
                voice.launch(i)
            } catch (e: Exception) {
                status.text = "Is phone par voice input nahi mila."
            }
        }

        val btnStart = Button(this)
        btnStart.text = "2. Shuru karein"
        btnStart.setOnClickListener {
            val task = input.text.toString().trim()
            if (task.isEmpty()) {
                status.text = "Pehle kaam likhein."
                return@setOnClickListener
            }
            scope.launch {
                AgentLoop.run(
                    task,
                    { status.text = it },
                    { msg -> confirmDialog(msg) }
                )
            }
        }

        val btnStop = Button(this)
        btnStop.text = "Roko (Stop)"
        btnStop.setOnClickListener { AgentLoop.stopRequested = true }

        box.addView(btnAccess)
        box.addView(input)
        box.addView(btnMic)
        box.addView(btnStart)
        box.addView(btnStop)
        box.addView(status)
        setContentView(box)
    }

    private suspend fun confirmDialog(msg: String): Boolean =
        suspendCancellableCoroutine { cont ->
            AlertDialog.Builder(this)
                .setTitle("Tasdeeq")
                .setMessage(msg)
                .setPositiveButton("Haan") { _, _ ->
                    if (cont.isActive) cont.resume(true)
                }
                .setNegativeButton("Nahi") { _, _ ->
                    if (cont.isActive) cont.resume(false)
                }
                .setOnCancelListener {
                    if (cont.isActive) cont.resume(false)
                }
                .show()
        }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}

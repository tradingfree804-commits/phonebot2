package com.example.phonebot

import android.content.Intent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object AgentLoop {

    const val SERVER_URL = "http://127.0.0.1:5000/step"
    const val MAX_STEPS = 15

    @Volatile
    var stopRequested = false

    private val http = OkHttpClient.Builder()
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val riskyWords = listOf(
        "send", "pay", "buy", "delete", "transfer", "call", "order"
    )

    private fun askServer(task: String, screen: String): JSONObject {
        val body = JSONObject()
            .put("task", task)
            .put("screen", screen)
            .toString()
            .toRequestBody("application/json".toMediaType())
        val req = Request.Builder().url(SERVER_URL).post(body).build()
        http.newCall(req).execute().use { r ->
            val outer = JSONObject(r.body!!.string())
            val text = outer.getString("text")
            val s = text.indexOf('{')
            val e = text.lastIndexOf('}')
            return JSONObject(text.substring(s, e + 1))
        }
    }

    private fun openApp(svc: BotService, label: String): Boolean {
        val pm = svc.packageManager
        val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(q, 0)
        val match = apps.firstOrNull {
            it.loadLabel(pm).toString().equals(label, true)
        } ?: apps.firstOrNull {
            it.loadLabel(pm).toString().contains(label, true)
        }
        if (match == null) return false
        val launch = pm.getLaunchIntentForPackage(match.activityInfo.packageName)
        if (launch == null) return false
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        svc.startActivity(launch)
        return true
    }

    suspend fun run(
        task: String,
        onStatus: (String) -> Unit,
        confirm: suspend (String) -> Boolean
    ) {
        stopRequested = false
        val svc = BotService.instance
        if (svc == null) {
            onStatus("Accessibility on nahi hai. Settings me PhoneBot on karein.")
            return
        }
        for (step in 1..MAX_STEPS) {
            if (stopRequested) {
                onStatus("Ruk gaya.")
                return
            }
            val screen = svc.readScreen()
            onStatus("Qadam $step: Claude se pooch raha hun...")
            val reply: JSONObject
            try {
                reply = withContext(Dispatchers.IO) { askServer(task, screen) }
            } catch (e: Exception) {
                onStatus("Server ghalti: ${e.message}")
                return
            }
            val action = reply.optString("action")
            val target = reply.optString("target")
            val text = reply.optString("text")
            onStatus("Qadam $step: $action $target $text")

            if (action == "done") {
                onStatus("Kaam mukammal.")
                return
            }

            val label = "$target $text".lowercase()
            if (riskyWords.any { label.contains(it) }) {
                if (!confirm("$action: $target $text")) {
                    onStatus("Aap ne mana kar diya. Ruk gaya.")
                    return
                }
            }

            when (action) {
                "open" -> openApp(svc, target)
                "tap" -> svc.tapByText(target)
                "type" -> svc.typeText(text)
                "scroll" -> svc.scrollDown()
                "back" -> svc.goBack()
                "home" -> svc.goHome()
                else -> {
                    onStatus("Na maloom action: $action")
                    return
                }
            }
            delay(1500)
        }
        onStatus("Hadd poori ho gayi ($MAX_STEPS qadam).")
    }
}

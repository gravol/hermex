package com.gravol.hermesclone.qa

import android.app.*
import android.content.Intent
import android.os.Bundle
import androidx.core.app.RemoteInput
import androidx.lifecycle.ViewModelProvider
import com.gravol.hermesclone.MainActivity
import com.gravol.hermesclone.net.WsClient
import com.gravol.hermesclone.ntfy.*
import com.gravol.hermesclone.state.AppViewModel
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import java.io.File

/** Explicit bench-only runner. Creates ONE disposable live session; never targets existing chats. */
class ReplyAuditProbe : Instrumentation() {
    override fun onCreate(args: Bundle?) {
        super.onCreate(args)
        if (args?.getString("live") == "yes") start() else finish(0, Bundle())
    }
    override fun onStart() {
        val result = Bundle()
        val test = runCatching { runBlocking {
            val ctx = targetContext
            val a = startActivitySync(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
            lateinit var vm: AppViewModel
            runOnMainSync { vm = ViewModelProvider(a)[AppViewModel::class.java] }
            val (gw, ws) = withTimeout(40000) {
                var ready: Pair<String,WsClient>? = null
                while (ready == null) {
                    val id = vm.state.value.activeGateway?.id
                    if (id != null) ReplyTransportHub.forGateway(id)?.let { ready = id to it }
                    if (ready == null) delay(150)
                }; ready!!
            }
            val profile = "default"
            val marker = "Count to 500 in words"
            val created = ws.rpc("session.create", buildJsonObject { put("profile",profile); put("source","gui"); put("close_on_disconnect",false) }).jsonObject
            val sid = created.getValue("stored_session_id").jsonPrimitive.content
            val short = created.getValue("session_id").jsonPrimitive.content
            val started = CompletableDeferred<Unit>(); val completed = CompletableDeferred<String>()
            val listener: (String,String?,JsonElement,Long?) -> Unit = { type,id,payload,_ ->
                if (id == short || id == sid) when(type) {
                    "message.delta" -> started.complete(Unit)
                    "message.complete" -> completed.complete(payload.jsonObject["status"].toString().trim('"'))
                    else -> Unit
                }
            }
            ws.addEventListener(listener)
            try {
                val title = "Audit ${System.currentTimeMillis()}"
                val svc = Intent(ctx,NtfyReplyService::class.java).putExtra(NtfyReplyService.EXTRA_SESSION_ID,sid).putExtra(NtfyReplyService.EXTRA_GW_ID,gw).putExtra(NtfyReplyService.EXTRA_PROFILE,profile).putExtra(NtfyReplyService.EXTRA_TITLE,title)
                val key = NtfyNotifications.KEY_REPLY_TEXT
                RemoteInput.addResultsToIntent(arrayOf(RemoteInput.Builder(key).build()),svc,Bundle().apply {putCharSequence(key,marker)})
                ctx.startForegroundService(svc)
                withTimeout(90000) { started.await() }
                ws.rpc("session.interrupt",buildJsonObject { put("profile",profile);put("session_id",short) })
                val status = withTimeout(30000) { completed.await() }; result.putString("terminal_status",status)
                val file = File(ctx.cacheDir,"audit-rpc-${System.currentTimeMillis()}.txt")
                file.writeText(vm.debugReport(setOf("rpc"))); val report = file.readText()
                check(report.lineSequence().any { "prompt.submit (" in it && "text(${marker.length+2} chars)" in it }); check(marker !in report)
                result.putString("export",file.absolutePath)
                check(status == "interrupted")
                val nm = ctx.getSystemService(NotificationManager::class.java)
                withTimeout(10000) { while (nm.activeNotifications.none { val e=it.notification.extras; e.getCharSequence(Notification.EXTRA_TITLE).toString().startsWith(title) && e.getCharSequence(Notification.EXTRA_TEXT).toString().contains("turn was interrupted") }) delay(100) }
                result.putString("notification","interrupted notice verified")
            } finally { ws.removeEventListener(listener) }
        } }; test.exceptionOrNull()?.let {result.putString("failure",it.toString())}; finish(if(test.isSuccess) -1 else 0,result)
    }
}

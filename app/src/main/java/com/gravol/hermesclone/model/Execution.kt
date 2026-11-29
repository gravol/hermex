package com.gravol.hermesclone.model

// ---------------------------------------------------------------------------
// vc86: Execution sheet (chat menu). Data comes from three live-session RPCs
// (VERIFIED 2026-11-29 in tui_gateway/methods_tools.py:283 process.list,
// methods_session_control.py:255 session.control.read, methods_subagents.py:53
// subagent.list) plus the todo.updated notification (tool_progress.py:377 —
// full snapshot {todos:[...], revision:N}, cached client-side since there is
// no todo read RPC). Official derives the sheet from the same events.

data class ExecGoal(
    val title: String,
    val status: String,            // active | paused | waiting | ...
    val turnsUsed: Int,
    val maxTurns: Int?,
    val subgoals: List<String>,
)

data class ExecTask(val content: String, val status: String)

data class ExecSubagent(
    val id: String,
    val goal: String,
    val status: String,
    val model: String,
    val toolCount: Int,
    val lastTool: String,
    val startedAt: Double?,        // epoch seconds
)

data class ExecProcess(
    val id: String,
    val command: String,
    val status: String,
    val uptimeSeconds: Double,
    val outputTail: String,
)

data class ExecutionSnapshot(
    val goal: ExecGoal? = null,
    val tasks: List<ExecTask> = emptyList(),
    val subagents: List<ExecSubagent> = emptyList(),
    val processes: List<ExecProcess> = emptyList(),
) {
    val isEmpty: Boolean get() =
        goal == null && tasks.isEmpty() && subagents.isEmpty() && processes.isEmpty()
}

/** "up 3s" / "up 2m14s" / "up 1h05m" — uptime rendering for process/subagent rows. */
fun humanizeUptime(seconds: Double): String {
    val s = seconds.toLong().coerceAtLeast(0)
    if (s < 60) return "up ${s}s"
    val m = s / 60
    if (m < 60) return "up ${m}m%02ds".format(s % 60)
    return "up ${m / 60}h%02dm".format(m % 60)
}

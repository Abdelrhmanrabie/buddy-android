package app.buddy.assistant

import android.content.Context
import com.omniroute.android.core.BidiText
import com.omniroute.android.data.activitylog.ActivityLogStore
import com.omniroute.android.data.activitylog.ActivityRecorder
import com.omniroute.android.usage.storage.AndroidSqlExecutor
import com.omniroute.android.usage.storage.LedgerDatabase

/**
 * Kotlin, inside this app's own package, calling this app's own package-private Java.
 *
 * That is the direction that needed proving: Kotlin can see `BuildInfo` - a package-private class with no
 * public surface - only because this file is in `app.buddy.assistant` like every Java file here. Put the
 * same Kotlin in a package of its own and it cannot, and making half of this app public to allow it would be
 * a much larger change than moving the file.
 *
 * Nothing here is invented: it reads the version the build already writes, and asks the merged code a real
 * question whose answer can be checked by eye.
 */
object OmniSeam {

    /** The gateway's own database, opened on first use. Buddy's chats and settings are not in it. */
    private var logDb: LedgerDatabase? = null
    private var log: ActivityRecorder? = null

    /**
     * A sign-in that failed, written where it can be read later: the agent, its account, the exit code, and everything
     * the process said. The log clips the payload at its own ceiling and records that it did.
     *
     * It never throws: a diagnostic that takes the sign-in screen down with it is worse than no diagnostic.
     */
    @JvmStatic
    fun signInFailed(context: Context, agent: String, account: String, exit: Int, output: String, file: String) {
        try {
            val recorder = log ?: run {
                val db = LedgerDatabase(context.applicationContext)
                logDb = db
                ActivityRecorder(sink = ActivityLogStore(AndroidSqlExecutor(db.writableDatabase))).also { log = it }
            }
            recorder.failure(
                kind = "signin",
                summary = "sign-in failed: " + agent + (if (account.isEmpty()) "" else " (" + account + ")") +
                    ", exit " + exit + (if (file.isEmpty()) "" else ", " + file),
                subject = agent,
                code = "signin_failed",
                payload = output
            )
        } catch (t: Throwable) {
            android.util.Log.w("Buddy sign-in", "the activity log", t)
        }
    }

    /** A line a check screen can show: this app's version, and the merged code answering a real question. */
    @JvmStatic
    fun selfCheckLine(): String {
        val version = BuildInfo.VERSION
        val arabic = BidiText.directionOf("مرحبا بالعالم")
        val english = BidiText.directionOf("Hello world")
        val path = BidiText.renderDirection("/sdcard/Download/report.pdf")
        val ok = arabic == com.omniroute.android.core.TextDir.RTL &&
            english == com.omniroute.android.core.TextDir.LTR &&
            path == com.omniroute.android.core.TextDir.LTR
        return "Buddy $version · Kotlin and Java cross both ways · " +
            "Arabic $arabic, English $english, path $path" +
            if (ok) "" else " (WRONG)"
    }
}

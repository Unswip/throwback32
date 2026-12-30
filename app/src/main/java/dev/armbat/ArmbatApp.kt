// Modified for Throwback32: GuestStorage.init runs first, so the log can use the debug-only tree; getAssets() answers with the guest's assets once a guest runs; a guest service slot process logs to its own file; the dex store's process and the crash report process start nothing.
package dev.armbat

import android.os.Handler
import android.os.Looper
import android.app.Application
import android.content.res.AssetManager
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Starts the log before anything else in the process.
 *
 * An activity cannot do it: the container's native library is loaded from a
 * worker thread during a launch, and a record written before the file exists
 * only reaches logcat. Starting here means the file begins with the process, so
 * the first thing a reader sees is the header rather than a launch halfway
 * through.
 *
 * A Java crash is also a crash of the whole run, and ART's default handler
 * prints it to stderr, which a zygote child does not keep. It goes through the
 * same file, right after the native records that led to it.
 */
class ArmbatApp : Application() {

    override fun onCreate() {
        super.onCreate()
        // The dex store's process (GuestDexStoreProvider) only serves files
        // to another build, and the crash report process (CrashWatchService)
        // reads the log of the run that just ended. Starting the log in either
        // would begin "current.log" again over that run.
        val process = Application.getProcessName()
        if (process.endsWith(DEX_STORE_PROCESS) || process.endsWith(REPORT_PROCESS)) {
            return
        }
        GuestStorage.init(this)
        ArmbatLog.init(this, GuestSlotService.logStem(Application.getProcessName()) ?: "current")
		GuestDexRuntime.initialize(this)
        installCrashHandler()
        watchMainThread()
        GuestPendingIntents.host = this
    }

    /**
     * Once a guest runs, the process's assets are the guest's (see
     * [ApkResources.processAssets]); before that, the container's own.
     */
    override fun getAssets(): AssetManager = guestAssets ?: super.getAssets()

    companion object {
        private const val DEX_STORE_PROCESS = ":dexstore"
        private const val REPORT_PROCESS = ":report"
        private const val STALL_SECONDS = 4
        private const val STALL_FRAMES = 25
        private val ENGINE_THREADS = listOf("GLThread", "Unity")
        private val ANALYTICS_STACK = listOf("com.flurry.", "android.os.", "java.")

        @Volatile
        var guestAssets: AssetManager? = null
    }

    /**
     * Writes where the main thread is while it does not answer. The platform
     * does not always give an ANR's trace to the report, and the log it always
     * carries is then the only record of the place. It repeats, so that the
     * stacks are still in the part of the log a report keeps.
     */
    private fun watchMainThread() {
        val main = Looper.getMainLooper().thread
        val handler = Handler(Looper.getMainLooper())
        Thread({
            val answered = AtomicBoolean(true)
            var waited = 0
            while (true) {
                if (answered.getAndSet(false)) {
                    waited = 0
                    handler.post { answered.set(true) }
                }
                Thread.sleep(1000)
                // Counted in sleeps, not by the clock: a frozen process is not a hung one.
                if (!answered.get() && ++waited % STALL_SECONDS == 0) {
                    logStacks(main, waited)
                }
            }
        }, "main-watch").apply { isDaemon = true }.start()
    }

    private fun logStacks(main: Thread, seconds: Int) {
        val others = Thread.getAllStackTraces().filterKeys { thread ->
            thread !== main && ENGINE_THREADS.any { thread.name.startsWith(it) }
        }
        ArmbatLog.w("Stall", "main thread silent for $seconds s")
        for ((thread, frames) in listOf(main to main.stackTrace) + others.toList()) {
            ArmbatLog.w("Stall", "\"${thread.name}\" ${thread.state}")
            for (frame in frames.take(STALL_FRAMES)) {
                ArmbatLog.w("Stall", "  at $frame")
            }
        }
        ArmbatLog.flush()
    }

    private fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            // An old analytics library dying on a thread of its own costs the
            // statistics only: that thread ends and the game goes on.
            if (thread !== Looper.getMainLooper().thread && analyticsOnly(error)) {
                ArmbatLog.w("Java", "analytics thread ${thread.name} ended: $error at ${error.stackTrace.first()}")
                return@setDefaultUncaughtExceptionHandler
            }
            ArmbatLog.e("Java", "uncaught in ${thread.name}", error)
            ArmbatLog.flush()
            if (previous != null) {
                previous.uncaughtException(thread, error)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
            }
        }
    }

    /** True when nothing but an analytics library and the platform is on the stack. */
    private fun analyticsOnly(error: Throwable): Boolean {
        val frames = error.stackTrace
        return frames.firstOrNull()?.className?.startsWith("com.flurry.") == true &&
            frames.all { frame -> ANALYTICS_STACK.any { frame.className.startsWith(it) } }
    }
}

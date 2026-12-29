package io.github.ahin042.dinowalker

import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowAnchor
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.openapi.wm.ToolWindowType
import com.intellij.openapi.wm.WindowManager
import com.intellij.openapi.wm.ex.ToolWindowManagerListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import javax.swing.JComponent

/**
 * Per-project controller: owns the command-file poller and the [DinoOverlay] that walks on this project's
 * bottom tool windows (Terminal, Run, Debug, CMake, ...). Each project gets its own state directory, so
 * terminals of different projects never talk to the wrong dino.
 */
@Service(Service.Level.PROJECT)
class DinoProjectService(private val project: Project, private val scope: CoroutineScope) : Disposable {

    private var overlay: DinoOverlay? = null

    /** Tool window the dino stands on, or stood on last. Only used on the EDT. */
    private var groundWindowId: String? = null

    @Volatile
    private var pollJob: Job? = null

    /** Directory exported to the shell as `DINO_WALKER_STATE_DIR`; null if it could not be created. */
    val stateDir: Path? by lazy { DinoShellFiles.projectStateDir(project.locationHash) }

    /**
     * Starts (or restarts) the walk on top of the current bottom tool window, with a Santa hat if [santa].
     * Safe to call from any thread.
     */
    fun start(santa: Boolean = false) = onEdt {
        updateGroundWindow()
        val terminal = toolWindow(TERMINAL_TOOL_WINDOW_ID)
        if (terminal != null && groundWindow() == null) {
            // e.g. `Dino: Start` from Find Action while everything is closed: the dino needs its ground.
            terminal.show {
                // On the first start nobody was listening yet when the terminal opened.
                updateGroundWindow()
                overlay().start(santa)
            }
        }
        else {
            overlay().start(santa)
        }
    }

    /** Drops the meteor; the dino disappears when the animation ends. Safe to call from any thread. */
    fun exit() = onEdt {
        overlay?.die()
    }

    /**
     * Starts watching `<stateDir>/command` on a background coroutine (never on the EDT).
     * Called when a terminal is opened for this project; cheap to call repeatedly.
     */
    fun ensurePolling() {
        if (pollJob != null) return
        synchronized(this) {
            if (pollJob != null) return
            val file = stateDir?.resolve(COMMAND_FILE_NAME) ?: return
            // A command left over from a previous IDE session must not fire now.
            runCatching { Files.deleteIfExists(file) }
            pollJob = scope.launch(Dispatchers.IO) {
                // Keep all work in pollOnce(): no locals live across delay(), so the compiler does not
                // need coroutine helpers that are missing from the Kotlin stdlib bundled with 2024.2.
                while (true) {
                    delay(POLL_INTERVAL_MS)
                    pollOnce(file)
                }
            }
        }
    }

    private fun pollOnce(file: Path) {
        when (val command = takeCommand(file)) {
            null -> Unit
            "start" -> start()
            "santa" -> start(santa = true)
            "exit", "stop" -> exit()
            else -> LOG.info("Dino Walker: ignoring unknown command '$command'")
        }
    }

    override fun dispose() = Unit

    private fun overlay(): DinoOverlay =
        overlay ?: DinoOverlay(::groundComponent).also {
            overlay = it
            Disposer.register(this, it)
            project.messageBus.connect(it).subscribe(ToolWindowManagerListener.TOPIC, object : ToolWindowManagerListener {
                override fun stateChanged(toolWindowManager: ToolWindowManager) = onEdt {
                    updateGroundWindow()
                    it.groundChanged()
                }
            })
        }

    /**
     * What the dino stands on: a visible bottom tool window, or the status bar in an IDE without the
     * Terminal plugin. Returns null while there is none; the overlay then waits for the next one.
     * Called on every animation tick, so it does not search: [updateGroundWindow] does that when the
     * state of a tool window changes.
     */
    private fun groundComponent(): JComponent? {
        if (project.isDisposed) return null
        groundWindow()?.let { return it.component }
        if (toolWindow(TERMINAL_TOOL_WINDOW_ID) != null) return null
        return WindowManager.getInstance().getIdeFrame(project)?.statusBar?.component
    }

    private fun groundWindow(): ToolWindow? = groundWindowId?.let(::toolWindow)?.takeIf(::canStandOn)

    private fun updateGroundWindow() {
        if (project.isDisposed) return
        val manager = ToolWindowManager.getInstance(project)
        val available = manager.toolWindowIdSet.filter { id -> manager.getToolWindow(id)?.let(::canStandOn) == true }
        // Nothing open: remember the last window.
        pickGround(available, manager.activeToolWindowId, groundWindowId)?.let { groundWindowId = it }
    }

    /** Docked at the bottom of the IDE window. The Terminal counts wherever the user has moved it. */
    private fun canStandOn(window: ToolWindow): Boolean =
        window.isVisible && (window.id == TERMINAL_TOOL_WINDOW_ID ||
            window.anchor == ToolWindowAnchor.BOTTOM &&
            (window.type == ToolWindowType.DOCKED || window.type == ToolWindowType.SLIDING))

    private fun toolWindow(id: String): ToolWindow? {
        if (project.isDisposed) return null
        return ToolWindowManager.getInstance(project).getToolWindow(id)
    }

    private fun onEdt(action: () -> Unit) {
        val app = ApplicationManager.getApplication()
        val safe = Runnable {
            try {
                action()
            }
            catch (e: Exception) {
                LOG.warn("Dino Walker: command failed", e)
            }
        }
        if (app.isDispatchThread) safe.run() else app.invokeLater(safe, project.disposed)
    }

    private fun takeCommand(file: Path): String? {
        if (!Files.exists(file)) return null
        return try {
            val text = Files.readString(file)
            Files.deleteIfExists(file)
            text.trim().lowercase().ifEmpty { null }
        }
        catch (_: NoSuchFileException) {
            null
        }
        catch (e: Exception) {
            LOG.warn("Dino Walker: could not read $file", e)
            runCatching { Files.deleteIfExists(file) }
            null
        }
    }

    companion object {
        private val LOG = logger<DinoProjectService>()

        const val COMMAND_FILE_NAME = "command"
        const val POLL_INTERVAL_MS = 150L
        private const val TERMINAL_TOOL_WINDOW_ID = "Terminal"

        /**
         * The focused window wins; otherwise the dino stays where it is, and only then falls back to the
         * Terminal or whichever window is open.
         */
        internal fun pickGround(available: Collection<String>, active: String?, current: String?): String? =
            listOf(active, current, TERMINAL_TOOL_WINDOW_ID).firstOrNull { it in available } ?: available.firstOrNull()

        fun getInstance(project: Project): DinoProjectService = project.service()
    }
}

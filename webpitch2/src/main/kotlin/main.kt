import io.github.oshai.kotlinlogging.KotlinLoggingConfiguration
import io.github.oshai.kotlinlogging.Level
import kotlinx.browser.document
import org.jetbrains.compose.web.renderComposable
import org.w3c.dom.svg.SVGElement
import ui.AppControls
import ui.AppState

fun main() {
    KotlinLoggingConfiguration.logLevel = Level.DEBUG

    val state = AppState()
    val controller = AppController(state)

    renderComposable(rootElementId = "content") {
        AppControls(controller)
        
        val isDarkMode = state.isDarkMode
        androidx.compose.runtime.SideEffect {
            if (isDarkMode) {
                document.body?.classList?.add("dark-mode")
            } else {
                document.body?.classList?.remove("dark-mode")
            }
            controller.darkModeChanged(isDarkMode)
        }
    }

    controller.setPitchGraphElement(document.getElementById("pitchGraph") as SVGElement)
    controller.generateSequence()
}

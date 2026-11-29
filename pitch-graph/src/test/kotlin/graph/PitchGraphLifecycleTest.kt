package graph

import kotlinx.browser.document
import org.w3c.dom.svg.SVGElement
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class PitchGraphLifecycleTest {
    @Test
    fun remountRestoresStateAndDisposedGraphStopsListening() {
        val svg = document.createElementNS("http://www.w3.org/2000/svg", "svg") as SVGElement
        document.body!!.appendChild(svg)
        val model = PitchGraphModel()
        model.reset(listOf(PitchDataWithTime(440f, 1f, 1000, 0)))
        model.toggleTargetSequenceShowing()
        model.setReferencePitch(440f)
        model.darkModeChanged(true)
        model.pitchData(330f, 1f)
        model.pitchData(200f, 0f)
        val graph = PitchGraph(svg, model)
        assertEquals(1, svg.querySelectorAll("circle[fill=red]").length)
        assertEquals(1, svg.querySelectorAll("circle[fill=green]").length)
        assertNotNull(svg.querySelector(".referencePitch"))
        assertNotNull(svg.querySelector("line[stroke=white]"))
        graph.dispose()
        graph.dispose()
        val count = svg.childNodes.length
        model.reset(emptyList())
        assertEquals(count, svg.childNodes.length)
        val remounted = PitchGraph(svg, model)
        assertEquals(0, svg.querySelectorAll("circle").length)
        remounted.dispose()
        svg.remove()
    }
}
package graph

import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.Element
import org.w3c.dom.svg.SVGElement
import org.w3c.dom.DOMRectReadOnly
import kotlin.Int
import kotlin.math.log2

external class ResizeObserver(callback: (Array<ResizeObserverEntry>, ResizeObserver) -> Unit) {
    fun observe(target: Element)
    fun unobserve(target: Element)
    fun disconnect()
}

abstract external class ResizeObserverEntry {
    val contentRect: DOMRectReadOnly
    val target: Element
}

class PitchGraph(private val svgElement: SVGElement, private val pitchGraphModel: PitchGraphModel) : PitchGraphModelListener {
    private var width = 500
    private var height = 500

    private val marginTop = 20
    private val marginBottom = 20
    private val marginLeft = 20
    private val marginRight = 120

    private val yMinValue = log2(PITCH_CLASS_FREQUENCIES.first().pitch)
    private val yMaxValue = log2(PITCH_CLASS_FREQUENCIES.last().pitch)


    private var startTime: Long = 0
    private var lastTimePoint: Long = 0
    private var pixelStepSize = 1
    private var windowStartAbsolute = 0L
    private var windowsEndAbsolute = 10000L

    private val outsideRangeShiftInMilliseconds = 1000
    private val rangeInMilliseconds = 10000

    private val idPointMap = mutableMapOf<Int, Element>()
    private val idsPointMap = mutableMapOf<Pair<Int, Int>, Element>()

    private val timeAxisElements = mutableListOf<Element>()

    private val idTargetPointMap = mutableMapOf<Int, Element>()
    private val idsTargetPointMap = mutableMapOf<Pair<Int, Int>, Element>()

    private var axisRightXStart = width - marginRight

    private var isTargetShowing = pitchGraphModel.isTargetSequenceShowing()

    private var isDarkMode = pitchGraphModel.isDarkMode()

    private var disposed = false
    private var generation = 0
    private val resizeObserver = ResizeObserver { entries, _ ->
        if (!disposed) {
            for (entry in entries) {
                onResize(entry.contentRect.width, entry.contentRect.height)
            }
        }
    }

    private var referencePitchElement: Element? = null

    class PitchCoordinateData(val midiNote: Int, val noteName: String, val frequency: Float, val yCoordinate: Int, val pitchClass: String)

    init {
        resizeObserver.observe(svgElement)

        lastTimePoint = pitchGraphModel.getLastCertainPitchTime() ?: 0L
        while (windowNeedsShift()) shiftWindowToRight()

        val rect = svgElement.getBoundingClientRect()
        if (rect.width > 0 && rect.height > 0) {
            width = rect.width.toInt()
            height = rect.height.toInt()
        }

        updateLayoutState()
        redraw()

        pitchGraphModel.addPitchDataListener(this)
    }

    fun dispose() {
        if (disposed) return
        disposed = true
        generation++
        pitchGraphModel.removePitchDataListener(this)
        resizeObserver.disconnect()
    }

    private fun onResize(newWidth: Double, newHeight: Double) {
        width = newWidth.toInt()
        height = newHeight.toInt()
        updateLayoutState()
        redraw()
    }

    private fun updateLayoutState() {
        axisRightXStart = width - marginRight
        svgElement.setAttribute("viewBox", "0 0 $width $height")
    }

    private fun redraw() {
        // Clear all SVG elements
        while (svgElement.firstChild != null) {
            svgElement.removeChild(svgElement.firstChild!!)
        }
        idPointMap.clear()
        idsPointMap.clear()
        timeAxisElements.clear()
        idTargetPointMap.clear()
        idsTargetPointMap.clear()
        referencePitchElement = null

        drawPitchAxis()
        drawReferencePitchLine()
        updateGraphBasedOnCurrentWindow()

        if (isTargetShowing) {
            showDataPoints(
                pitchGraphModel.getTargetSequence(),
                idTargetPointMap,
                idsTargetPointMap,
                "green"
            )
        }
    }

    private fun transformToX(timestamp: Long): Int {
        val drawableWidth = width - marginLeft - marginRight
        val x = ((timestamp - windowStartAbsolute).toDouble() / (windowsEndAbsolute - windowStartAbsolute) * drawableWidth * pixelStepSize).toInt()
        return x + marginLeft
    }

    private fun transformToY(pitch: Float): Int {
        val drawableHeight = height - marginTop - marginBottom
        val pitchOnLogScale = log2(pitch)
        val relativeY = ((yMaxValue - pitchOnLogScale) / (yMaxValue - yMinValue)) * drawableHeight
        return (relativeY + marginTop).toInt()
    }

    private fun clearAndDrawLine(
        idPointsToConnect: List<Int>,
        idPointMap2: MutableMap<Int, Element>,
        idsPointMap2: MutableMap<Pair<Int, Int>, Element>
    ) {
        idsPointMap2.values.forEach { it.remove() }
        idsPointMap2.clear()

        if (idPointsToConnect.size < 2) {
            return
        }

        var previousId = idPointsToConnect.first()
        for (id in idPointsToConnect.subList(1, idPointsToConnect.size)) {
            val previousPoint = idPointMap2[previousId]
            val currentPoint = idPointMap2[id]

            if (previousPoint == null || currentPoint == null) {
                previousId = id
                continue
            }

            idsPointMap2[Pair(previousId, id)] = connectPointsWithLine(
                previousPoint.getAttribute("cx")!!.toInt(),
                previousPoint.getAttribute("cy")!!.toInt(),
                currentPoint.getAttribute("cx")!!.toInt(),
                currentPoint.getAttribute("cy")!!.toInt()
            )
            previousId = id
        }
    }


    private fun windowNeedsShift(): Boolean {
        return lastTimePoint > windowsEndAbsolute
    }

    private fun movePointsIfNeeded(): Boolean {
        var pointsShifted = false
        while (windowNeedsShift()) {
            pointsShifted = true
            shiftPoints()
        }
        return pointsShifted
    }

    private fun shiftPoints() {
        shiftWindowToRight()
        updateGraphBasedOnCurrentWindow()
    }

    private fun updateGraphBasedOnCurrentWindow() {
        drawTimeAxis()
        pitchGraphModel.getCertainPointsInRange(windowStartAbsolute, windowsEndAbsolute).let { dataPointsToShow ->
            showDataPoints(dataPointsToShow, idPointMap, idsPointMap, "red")
        }
    }

    private fun showDataPoints(
        dataPointsToShow: List<PitchDataWithTime>,
        idPointMap2: MutableMap<Int, Element>,
        idsPointMap2: MutableMap<Pair<Int, Int>, Element>,
        colour: String
    ) {
        val idsOfPointsToShow = dataPointsToShow.map { it.id }
        idPointMap2.keys.filter { !idsOfPointsToShow.contains(it) }.forEach {
            // These are points that are no longer showing
            idPointMap2[it]?.remove()
            idPointMap2.remove(it)
        }

        dataPointsToShow.forEach { dataPoint ->
            if (idPointMap2.containsKey(dataPoint.id)) {
                // This is a data point that should still be showing
                val existingPoint = idPointMap2[dataPoint.id]
                existingPoint?.setAttribute("cx", transformToX(dataPoint.timeStamp).toString())
            } else {
                // This is a new point
                idPointMap2[dataPoint.id] =
                    addPointToGraph(
                        transformToX(dataPoint.timeStamp),
                        transformToY(dataPoint.pitch),
                        colour
                    )
            }
        }

        clearAndDrawLine(idsOfPointsToShow, idPointMap2, idsPointMap2)
    }

    private fun shiftWindowToRight() {
        windowsEndAbsolute += outsideRangeShiftInMilliseconds
        windowStartAbsolute += outsideRangeShiftInMilliseconds
    }

    override fun newPitchDataReceived(pitchData: PitchDataWithTime) {
        lastTimePoint = pitchData.timeStamp
        val currentGeneration = generation
        window.requestAnimationFrame { _: Double ->
            if (!disposed && generation == currentGeneration) updateWithData(pitchData)
        }
    }

    private fun updateWithData(pitchData: PitchDataWithTime) {
        val xCoord = transformToX(pitchData.timeStamp)
        val yCoord = transformToY(pitchData.pitch)

        idPointMap[pitchData.id] = addPointToGraph(xCoord, yCoord, "red")
        if (!movePointsIfNeeded()) {
            // TODO This can be done more efficiently since the IDs of the points to connect have already been sent to the graph
            clearAndDrawLine(
                pitchGraphModel.getCertainPointsInRange(windowStartAbsolute, windowsEndAbsolute).map { it.id },
                idPointMap,
                idsPointMap
            )
        }
    }


    private fun turnYAxis(yCoord: Int) = height - yCoord

    override fun uncertainPitchReceived(timestamp: Long) {
        // TODO Mark in graph
    }

    override fun targetSequenceShowing(isShowing: Boolean) {
        if (isTargetShowing == isShowing) return
        isTargetShowing = isShowing
        redraw()
    }

    override fun darkModeChanged(isDarkMode: Boolean) {
        if (this.isDarkMode == isDarkMode) return
        this.isDarkMode = isDarkMode
        redraw()
    }

    override fun pitchDataCleared() {
        resetTimeWindow()
        redraw()
    }

    override fun referencePitchChanged(referencePitch: Float?) {
        drawReferencePitchLine()
    }

    private fun resetTimeWindow() {
        generation++
        startTime = 0
        lastTimePoint = 0
        pixelStepSize = 1
        windowStartAbsolute = 0L
        windowsEndAbsolute = 10000L
    }

    override fun reset() {
        resetTimeWindow()
        // The model hides the target sequence when it is reset
        isTargetShowing = false

        idPointMap.values.forEach { it.remove() }
        idPointMap.clear()
        idsPointMap.values.forEach { it.remove() }
        idsPointMap.clear()
        timeAxisElements.forEach { it.remove() }
        timeAxisElements.clear()
        idTargetPointMap.values.forEach { it.remove() }
        idTargetPointMap.clear()
        idsTargetPointMap.values.forEach { it.remove() }
        idsTargetPointMap.clear()
        referencePitchElement?.remove()
        referencePitchElement = null

        drawTimeAxis()
        drawPitchAxis()
    }

    private fun drawReferencePitchLine() {
        referencePitchElement?.remove()
        referencePitchElement = pitchGraphModel.getReferencePitch()?.let { referencePitch ->
            val yCoord = transformToY(referencePitch)
            document.createElementNS(SVG_NAMESPACE_URI, "line").also {
                with(it) {
                    setAttribute("x1", "$marginLeft")
                    setAttribute("y1", "$yCoord")
                    setAttribute("x2", "${width - marginRight}")
                    setAttribute("y2", "$yCoord")
                    setAttribute("class", "referencePitch")
                }
                svgElement.appendChild(it)
            }
        }
    }


    private fun addPointToGraph(xCoord: Int, yCoord: Int, colour: String): Element {
        return document.createElementNS(SVG_NAMESPACE_URI, "circle").also {
            with(it) {
                setAttribute("cx", "$xCoord")
                setAttribute("cy", "$yCoord")
                setAttribute("r", "2")
                setAttribute("fill", colour)
            }
        }.also {
            svgElement.appendChild(it)
        }

    }

    private fun connectPointsWithLine(xCoord: Int, yCoord: Int, previousXCoord: Int, previousYCoord: Int): Element {
        return document.createElementNS(SVG_NAMESPACE_URI, "line").also {
            with(it) {
                setAttribute("x1", "$previousXCoord")
                setAttribute("y1", "$previousYCoord")
                setAttribute("x2", "$xCoord")
                setAttribute("y2", "$yCoord")
                setAttribute("stroke", if (isDarkMode) "white" else "black")
            }
        }.also {
            svgElement.appendChild(it)
        }
    }


    private fun drawTimeAxis() {
        timeAxisElements.forEach { it.remove() }
        timeAxisElements.clear()

        val startSecond = (windowStartAbsolute / 1000).toInt()
        val endSecond = (windowsEndAbsolute / 1000).toInt()

        for (second in startSecond..endSecond) {
            val timestamp = second * 1000L
            val x = transformToX(timestamp)

            if (x < marginLeft || x > width - marginRight) {
                continue
            }

            val isMajorTick = second % 5 == 0
            val tickHeight = if (isMajorTick) 10 else 5

            document.createElementNS(SVG_NAMESPACE_URI, "line").also {
                it.setAttribute("x1", "$x")
                it.setAttribute("y1", "${height - marginBottom}")
                it.setAttribute("x2", "$x")
                it.setAttribute("y2", "${height - marginBottom + tickHeight}")
                it.setAttribute("stroke", if (isDarkMode) "white" else "black")
                svgElement.appendChild(it)
                timeAxisElements.add(it)
            }

            if (isMajorTick) {
                document.createElementNS(SVG_NAMESPACE_URI, "text").also {
                    it.setAttribute("x", "$x")
                    it.setAttribute("y", "${height - marginBottom + 20}")
                    it.setAttribute("text-anchor", "middle")
                    it.setAttribute("class", "timeAxis")
                    it.textContent = "$second"
                    svgElement.appendChild(it)
                    timeAxisElements.add(it)
                }
            }
        }
    }


    private fun drawPitchAxis() {
        val pitchCoordinateData: List<PitchCoordinateData> = PITCH_CLASS_FREQUENCIES.map { pitchClassFrequency ->
            PitchCoordinateData(
                pitchClassFrequency.midiNote,
                pitchClassFrequency.note,
                pitchClassFrequency.pitch,
                transformToY(pitchClassFrequency.pitch),
                pitchClassFrequency.pitchClass
            )
        }.toList()

        pitchCoordinateData.forEach { pitchData ->
            drawBackgroundLine(pitchData.yCoordinate, pitchData.pitchClass)

            // Note Name column
            document.createElementNS(SVG_NAMESPACE_URI, "text").also {
                it.setAttribute("x", "${axisRightXStart + 5}")
                it.setAttribute("y", "${pitchData.yCoordinate}")
                it.setAttribute("dominant-baseline", "middle")
                it.setAttribute("class", "pitchAxis")
                it.textContent = pitchData.noteName
                svgElement.appendChild(it)
            }

            // MIDI Note column
            document.createElementNS(SVG_NAMESPACE_URI, "text").also {
                it.setAttribute("x", "${axisRightXStart + 40}")
                it.setAttribute("y", "${pitchData.yCoordinate}")
                it.setAttribute("dominant-baseline", "middle")
                it.setAttribute("class", "pitchAxis")
                it.textContent = "${pitchData.midiNote}"
                svgElement.appendChild(it)
            }

            // Frequency column
            document.createElementNS(SVG_NAMESPACE_URI, "text").also {
                it.setAttribute("x", "${axisRightXStart + 75}")
                it.setAttribute("y", "${pitchData.yCoordinate}")
                it.setAttribute("dominant-baseline", "middle")
                it.setAttribute("class", "pitchAxis")
                it.textContent = formatPitchFrequency(pitchData.frequency)
                svgElement.appendChild(it)
            }
        }
    }


    private fun drawBackgroundLine(yCoord: Int, pitchClass: String) {
        val backgroundElement = document.createElementNS(SVG_NAMESPACE_URI, "line").also {
            with(it) {
                setAttribute("x1", "0")
                setAttribute("y1", "$yCoord")
                setAttribute("x2", "${width - marginRight}")
                setAttribute("y2", "$yCoord")
                setAttribute("class", "pitch-$pitchClass")
            }
        }
        svgElement.appendChild(backgroundElement)
    }


    companion object {
        internal const val SVG_NAMESPACE_URI = "http://www.w3.org/2000/svg"

        private fun formatPitchFrequency(pitch: Float): String {
            return pitch.asDynamic().toFixed(2) as String
        }

    }


}
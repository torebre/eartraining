package graph

import io.github.oshai.kotlinlogging.KotlinLogging
import kotlin.js.Date

open class PitchGraphModel : PitchGraphModelInterface {

    private val uncertaintyCutoff = 0.01

    private var idCounter = 0
    private var targetSequenceShowing = false

    private val receivedPitchData = mutableListOf<PitchDataWithTime>()
    private val pitchDataListeners = mutableListOf<PitchGraphModelListener>()

    private var targetSequence = listOf<PitchDataWithTime>()

    private var referencePitch: Float? = null
    private var isDarkMode = false

    private var startTime: Long? = null

    private val logger = KotlinLogging.logger {}


    fun pitchData(pitch: Float, certainty: Float) {
        val timeNow = Date.now().toLong()
        if(startTime == null) {
            startTime = timeNow
        }

        startTime?.let {
            addPitchDataWithTime(PitchDataWithTime(pitch,
                certainty,
                timeNow - it,
                idCounter++))
        }
    }

    fun reset(targetSequence: List<PitchDataWithTime>) {
        receivedPitchData.clear()
        targetSequenceShowing = false
        this.targetSequence = targetSequence
        referencePitch = null
        startTime = null
        idCounter = 0

        pitchDataListeners.forEach { it.reset() }
    }

    /**
     * Removes the received pitch data and the reference pitch, but keeps the target sequence.
     */
    fun clearPitchData() {
        receivedPitchData.clear()
        referencePitch = null
        startTime = null
        idCounter = 0

        pitchDataListeners.forEach { it.pitchDataCleared() }
    }

    fun setReferencePitch(referencePitch: Float?) {
        this.referencePitch = referencePitch
        pitchDataListeners.forEach { it.referencePitchChanged(referencePitch) }
    }

    fun getReferencePitch(): Float? {
        return referencePitch
    }

    fun getLastCertainPitchTime(): Long? = receivedPitchData.lastOrNull { it.certainty >= uncertaintyCutoff }?.timeStamp

    fun getCertainPointsInRange(start: Long, end: Long): List<PitchDataWithTime> =
        receivedPitchData.filter { it.certainty >= uncertaintyCutoff && it.timeStamp in start until end }

    fun isDarkMode(): Boolean = isDarkMode

    protected fun addPitchDataWithTime(pitchDataWithTime: PitchDataWithTime) {
        receivedPitchData.add(pitchDataWithTime)

        if (pitchDataWithTime.certainty < uncertaintyCutoff) {
            pitchDataListeners.forEach { it.uncertainPitchReceived(pitchDataWithTime.timeStamp) }
        } else {
            pitchDataListeners.forEach { it.newPitchDataReceived(pitchDataWithTime) }
        }
    }

    override fun getPointsInRange(startRangeTimeStamp: Long, endRangeTimeStamp: Long): List<PitchDataWithTime> {
        // TODO This can be made more efficient if the underlying data structure can make use a time index
        return receivedPitchData.filter { pitchDataWithTime ->
            pitchDataWithTime.timeStamp in (startRangeTimeStamp + 1) until endRangeTimeStamp
        }

    }

    override fun getTargetSequencePointsInRange(startRangeTimeStamp: Long, endRangeTimeStamp: Long): List<PitchDataWithTime> {
        // TODO This can be made more efficient if the underlying data structure can make use a time index
        return getTargetSequence().filter { pitchDataWithTime ->
            pitchDataWithTime.timeStamp in (startRangeTimeStamp + 1) until endRangeTimeStamp
        }

    }

    override fun getTargetSequence(): List<PitchDataWithTime> {
        return targetSequence
    }

    override fun toggleTargetSequenceShowing() {
        targetSequenceShowing = !targetSequenceShowing
        pitchDataListeners.forEach { it.targetSequenceShowing(targetSequenceShowing) }
    }

    fun isTargetSequenceShowing(): Boolean {
        return targetSequenceShowing
    }

    fun darkModeChanged(isDarkMode: Boolean) {
        this.isDarkMode = isDarkMode
        pitchDataListeners.forEach { it.darkModeChanged(isDarkMode) }
    }

    fun addPitchDataListener(pitchGraphModelListener: PitchGraphModelListener) =
        pitchDataListeners.add(pitchGraphModelListener)

    fun removePitchDataListener(pitchGraphModelListener: PitchGraphModelListener) =
        pitchDataListeners.remove(pitchGraphModelListener)


}
package graph

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PitchGraphModelTest {

    @Test
    fun pitchInputNotifiesListenersAndRemovalStopsNotifications() {
        val model = PitchGraphModel()
        val received = mutableListOf<PitchDataWithTime>()
        val uncertain = mutableListOf<Long>()
        val listener = object : PitchGraphModelListener {
            override fun newPitchDataReceived(pitchData: PitchDataWithTime) { received.add(pitchData) }
            override fun uncertainPitchReceived(timestamp: Long) { uncertain.add(timestamp) }
            override fun targetSequenceShowing(isShowing: Boolean) {}
            override fun reset() {}
            override fun pitchDataCleared() {}
            override fun referencePitchChanged(referencePitch: Float?) {}
            override fun darkModeChanged(isDarkMode: Boolean) {}
        }
        model.addPitchDataListener(listener)
        model.pitchData(440f, 0.9f)
        model.pitchData(220f, 0.001f)
        assertEquals(440f, received.single().pitch)
        assertEquals(1, uncertain.size)
        assertEquals(0L, received.single().timeStamp)
        model.removePitchDataListener(listener)
        model.pitchData(330f, 1f)
        assertEquals(1, received.size)
        model.reset(emptyList())
        assertTrue(model.getPointsInRange(-1, 10000).isEmpty())
    }

    @Test
    fun clearPitchDataKeepsTargetSequenceAndRemovesReferencePitch() {
        val targetSequence = listOf(PitchDataWithTime(440.0f, 1.0f, 0, 0), PitchDataWithTime(440.0f, 1.0f, 1000, 1))
        val pitchGraphModel = PitchGraphModel()
        pitchGraphModel.reset(targetSequence)
        pitchGraphModel.setReferencePitch(440.0f)
        pitchGraphModel.pitchData(440.0f, 1.0f)

        assertEquals(440.0f, pitchGraphModel.getReferencePitch())
        assertEquals(1, pitchGraphModel.getPointsInRange(-1, 10000).size)

        pitchGraphModel.clearPitchData()

        assertNull(pitchGraphModel.getReferencePitch())
        assertTrue(pitchGraphModel.getPointsInRange(-1, 10000).isEmpty())
        assertEquals(targetSequence, pitchGraphModel.getTargetSequence())
    }

    @Test
    fun midiNoteToFrequencyTest() {
        assertEquals(440.0f, midiNoteToFrequency(69))
        assertEquals(880.0f, midiNoteToFrequency(81))
    }

}

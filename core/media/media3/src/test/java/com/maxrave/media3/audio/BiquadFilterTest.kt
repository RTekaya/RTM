package com.maxrave.media3.audio

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

private const val SAMPLE_RATE = 48000

private fun rmsOf(samples: DoubleArray): Double {
    var sumSquares = 0.0
    for (s in samples) sumSquares += s * s
    return kotlin.math.sqrt(sumSquares / samples.size)
}

private fun generateTone(frequencyHz: Double, durationSamples: Int): DoubleArray =
    DoubleArray(durationSamples) { i -> sin(2.0 * PI * frequencyHz * i / SAMPLE_RATE) }

private fun BiquadFilter.processMonoBlock(input: DoubleArray): DoubleArray {
    val out = DoubleArray(input.size)
    for (i in input.indices) out[i] = processSampleMono(input[i])
    return out
}

class BiquadFilterTest {
    @Test
    fun lowPass_attenuatesHighFrequencyMoreThanLowFrequency() {
        val filter = BiquadFilter()
        filter.updateCoefficients(cutoffHz = 500f, sampleRate = SAMPLE_RATE, type = BiquadFilter.FilterType.LOW_PASS)

        val lowTone = generateTone(100.0, 4096)
        val highTone = generateTone(8000.0, 4096)

        val lowOut = filter.processMonoBlock(lowTone)
        filter.reset()
        val highOut = filter.processMonoBlock(highTone)

        // Drop the filter's settling transient before comparing steady-state amplitude.
        val lowRms = rmsOf(lowOut.copyOfRange(512, lowOut.size))
        val highRms = rmsOf(highOut.copyOfRange(512, highOut.size))
        val inputRms = rmsOf(lowTone.copyOfRange(512, lowTone.size))

        // A 500 Hz low-pass should pass a 100 Hz tone almost unattenuated...
        assertTrue("expected low tone to pass through largely unattenuated, got rms=$lowRms", lowRms > inputRms * 0.9)
        // ...and strongly attenuate an 8 kHz tone (more than an order of magnitude above cutoff).
        assertTrue("expected high tone to be heavily attenuated, got rms=$highRms", highRms < inputRms * 0.1)
    }

    @Test
    fun highPass_attenuatesLowFrequencyMoreThanHighFrequency() {
        val filter = BiquadFilter()
        filter.updateCoefficients(cutoffHz = 2000f, sampleRate = SAMPLE_RATE, type = BiquadFilter.FilterType.HIGH_PASS)

        val lowTone = generateTone(100.0, 4096)
        val highTone = generateTone(10000.0, 4096)

        val lowOut = filter.processMonoBlock(lowTone)
        filter.reset()
        val highOut = filter.processMonoBlock(highTone)

        val lowRms = rmsOf(lowOut.copyOfRange(512, lowOut.size))
        val highRms = rmsOf(highOut.copyOfRange(512, highOut.size))
        val inputRms = rmsOf(highTone.copyOfRange(512, highTone.size))

        assertTrue("expected low tone to be heavily attenuated, got rms=$lowRms", lowRms < inputRms * 0.1)
        assertTrue("expected high tone to pass through largely unattenuated, got rms=$highRms", highRms > inputRms * 0.9)
    }

    @Test
    fun reset_clearsFilterStateBackToSilence() {
        val filter = BiquadFilter()
        filter.updateCoefficients(cutoffHz = 500f, sampleRate = SAMPLE_RATE, type = BiquadFilter.FilterType.LOW_PASS)
        filter.processMonoBlock(generateTone(100.0, 1024))

        filter.reset()

        // With cleared state, feeding silence must produce silence (no leftover ringing).
        val silentOut = filter.processMonoBlock(DoubleArray(8))
        assertTrue(silentOut.all { it == 0.0 })
    }

    @Test
    fun stereo_processesChannelsIndependently() {
        val filter = BiquadFilter()
        filter.updateCoefficients(cutoffHz = 500f, sampleRate = SAMPLE_RATE, type = BiquadFilter.FilterType.LOW_PASS)

        val leftLow = generateTone(100.0, 2048)
        val rightHigh = generateTone(8000.0, 2048)
        val leftOut = DoubleArray(2048)
        val rightOut = DoubleArray(2048)
        for (i in 0 until 2048) {
            val (l, r) = filter.processStereo(leftLow[i], rightHigh[i])
            leftOut[i] = l
            rightOut[i] = r
        }

        val leftRms = rmsOf(leftOut.copyOfRange(512, leftOut.size))
        val rightRms = rmsOf(rightOut.copyOfRange(512, rightOut.size))
        val leftInputRms = rmsOf(leftLow.copyOfRange(512, leftLow.size))
        val rightInputRms = rmsOf(rightHigh.copyOfRange(512, rightHigh.size))

        assertTrue(leftRms > leftInputRms * 0.9)
        assertTrue(rightRms < rightInputRms * 0.1)
    }
}

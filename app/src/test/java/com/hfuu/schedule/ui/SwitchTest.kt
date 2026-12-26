package com.hfuu.schedule.ui

import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import com.hfuu.schedule.ui.theme.SwitchSpring
import com.hfuu.schedule.ui.theme.thumbLeft
import com.hfuu.schedule.ui.viewmodel.SwitchPreference
import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Test

class SwitchTest {
    @Test fun thumbStaysInsideTrackAndMirrorsAtAnyWidth() {
        for (travel in listOf(16f, 20f, 22f)) for (i in -10..110) {
            val p = i / 100f
            val left = thumbLeft(p, travel, false)
            assertTrue(left in 0f..travel)
            assertEquals(travel, left + thumbLeft(p, travel, true), .0001f)
        }
    }

    @Test fun rapidReversalKeepsVelocityAndPosition() {
        val forward = TargetBasedAnimation(SwitchSpring, Float.VectorConverter, 0f, 1f)
        for (hz in listOf(60, 90, 120)) {
            val dt = 1_000_000_000L / hz
            val time = dt * 4
            val x = forward.getValueFromNanos(time)
            val velocity = forward.getVelocityVectorFromNanos(time).value
            val reverse = TargetBasedAnimation(SwitchSpring, Float.VectorConverter,
                x, 0f, AnimationVector1D(velocity))
            assertEquals(x, reverse.getValueFromNanos(0), .0001f)
            assertEquals(velocity, reverse.getVelocityVectorFromNanos(0).value, .001f)
            assertEquals(0f, reverse.getValueFromNanos(reverse.durationNanos), .001f)
            val samples = (0..hz).map { forward.getValueFromNanos(it * dt) }
            assertTrue(samples.zipWithNext().all { (a, b) -> b - a in 0f..0.16f })
        }
    }

    @Test fun slowSaveCannotOverwriteRapidReversal() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val saved = MutableStateFlow(false)
            val gate = CompletableDeferred<Unit>()
            val writes = mutableListOf<Boolean>()
            val setting = SwitchPreference(scope, saved, false, {
                writes.add(it)
                gate.await()
                saved.value = it
            }, { fail("unexpected write failure") })
            setting.set(true)
            assertTrue(setting.value.value)
            assertFalse(saved.value)
            setting.set(false)
            assertFalse(setting.value.value)
            gate.complete(Unit)
            assertEquals(listOf(true, false), writes)
            assertFalse(saved.value)
            assertFalse(setting.value.value)
        } finally {
            scope.cancel()
        }
    }

    @Test fun failedSaveRestoresOriginalAndAllowsRetry() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val saved = MutableStateFlow(true)
            var errors = 0
            val setting = SwitchPreference(scope, saved, true, {
                if (errors == 0) throw IOException("full")
                saved.value = it
            }, { errors++ })
            setting.set(false)
            assertEquals(1, errors)
            assertTrue(setting.value.value)
            setting.set(false)
            assertFalse(setting.value.value)
            assertFalse(saved.value)
        } finally {
            scope.cancel()
        }
    }
}

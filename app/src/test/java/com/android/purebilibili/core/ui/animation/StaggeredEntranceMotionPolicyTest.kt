package com.android.purebilibili.core.ui.animation

import com.android.purebilibili.core.ui.adaptive.MotionTier
import com.android.purebilibili.core.ui.motion.resolveEffectiveEntranceMotionSpec
import com.android.purebilibili.core.ui.motion.resolveEntranceFrame
import com.android.purebilibili.core.ui.motion.resolveEntranceMotionSpec
import com.android.purebilibili.core.ui.motion.resolveEntranceStaggerDelayMs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StaggeredEntranceMotionPolicyTest {

    @Test
    fun reducedMotion_usesShorterDelayAndSmallerOffset() {
        val policy = resolveEntranceMotionSpec(MotionTier.Reduced)
        val normal = resolveEntranceMotionSpec(MotionTier.Normal)
        assertTrue(policy.staggerStepMs <= 12)
        assertEquals(72, resolveEntranceStaggerDelayMs(50, policy))
        assertTrue(policy.stiffness > normal.stiffness)
        assertTrue(policy.offsetDp <= 8f)
        assertTrue(policy.initialScale >= 0.985f)
    }

    @Test
    fun normalMotion_shouldReduceQueueingAndTotalDuration() {
        val policy = resolveEntranceMotionSpec(MotionTier.Normal)
        assertEquals(22, resolveEntranceStaggerDelayMs(1, policy))
        assertEquals(160, resolveEntranceStaggerDelayMs(50, policy))
        assertTrue(policy.stiffness >= 380f)
        assertTrue(policy.dampingRatio >= 0.9f)
        assertTrue(policy.initialScale >= 0.95f)
    }

    @Test
    fun enhancedMotion_isExpressiveButScaleIsConstrained() {
        val normal = resolveEntranceMotionSpec(MotionTier.Normal)
        val enhanced = resolveEntranceMotionSpec(MotionTier.Enhanced)
        assertTrue(enhanced.offsetDp >= normal.offsetDp)
        assertTrue(enhanced.stiffness < normal.stiffness)
        assertTrue(enhanced.initialScale < normal.initialScale)
        assertTrue(enhanced.initialScale >= 0.92f)
    }

    @Test
    fun completedEntrance_keepsFinalValues() {
        val state = resolveEntranceFrame(1f, resolveEntranceMotionSpec(MotionTier.Normal))
        assertEquals(1f, state.alpha)
        assertEquals(0f, state.translationYDp)
        assertEquals(1f, state.scale)
    }

    @Test
    fun shouldNotAnimate_whenSystemOrUserDisablesMotion() {
        for ((enabled, reduced) in listOf(true to true, false to false, false to true)) {
            val policy = resolveEffectiveEntranceMotionSpec(MotionTier.Normal, enabled, reduced)
            assertFalse(policy.animate)
            assertEquals(0, resolveEntranceStaggerDelayMs(50, policy))
        }
    }
}

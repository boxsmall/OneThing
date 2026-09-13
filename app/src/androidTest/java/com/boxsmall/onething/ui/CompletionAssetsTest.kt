package com.boxsmall.onething.ui

import androidx.test.platform.app.InstrumentationRegistry
import com.airbnb.lottie.LottieCompositionFactory
import com.boxsmall.onething.R
import org.junit.Assert.*
import org.junit.Test
import org.json.JSONObject

class CompletionAssetsTest {
    @Test fun allFourAnimationsParseOnAndroidAndStayOffline() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        for (id in listOf(R.raw.complete_success, R.raw.complete_streak_3, R.raw.complete_streak_7, R.raw.complete_streak_30)) {
            val result = LottieCompositionFactory.fromRawResSync(context, id)
            assertNull(result.exception)
            val composition = requireNotNull(result.value)
            assertTrue(composition.bounds.width() > 0)
            assertEquals(composition.bounds.width(), composition.bounds.height())
            assertEquals(60f, composition.frameRate, 0.01f)
            assertTrue(composition.duration in 2990f..3000f)
            assertTrue(composition.images.isEmpty())
            context.resources.openRawResource(id).use {
                val bytes = it.readBytes()
                assertTrue(bytes.size < 200_000)
                val json = JSONObject(bytes.toString(Charsets.UTF_8))
                assertEquals(1080, json.getInt("w"))
                assertEquals(1080, json.getInt("h"))
            }
        }
    }
}

package com.android.purebilibili.feature.video

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.android.purebilibili.R
import com.android.purebilibili.data.model.VideoLoadError
import com.android.purebilibili.feature.video.screen.TabletVideoLoadError
import com.android.purebilibili.feature.video.viewmodel.VideoPlaybackUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class TabletVideoLoadErrorTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun unavailableVideoExplainsFailureAndLetsViewerGoBack() {
        val state = VideoPlaybackUiState.Error(VideoLoadError.VideoNotFound, canRetry = false)
        var back = 0
        compose.setContent {
            MaterialTheme { TabletVideoLoadError(state, { error("Unexpected retry") }, { back++ }) }
        }
        compose.onNodeWithText(state.msg).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.w10v_retry)).assertDoesNotExist()
        compose.onNodeWithContentDescription(context.getString(R.string.common_back)).performClick()
        compose.runOnIdle { assertEquals(1, back) }
    }

    @Test
    fun networkFailureRetriesOnlyWhenTapped() {
        val state = VideoPlaybackUiState.Error(VideoLoadError.NetworkError)
        var retries = 0
        compose.setContent {
            MaterialTheme { TabletVideoLoadError(state, { retries++ }, {}) }
        }
        compose.onNodeWithText(state.msg).assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, retries) }
        compose.onNodeWithText(context.getString(R.string.w10v_retry)).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, retries) }
    }
}

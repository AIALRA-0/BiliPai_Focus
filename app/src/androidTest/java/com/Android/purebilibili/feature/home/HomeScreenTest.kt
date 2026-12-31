package com.android.purebilibili.feature.home

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import kotlinx.coroutines.channels.Channel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.purebilibili.feature.home.components.BottomNavItem
import com.android.purebilibili.feature.home.components.FrostedBottomBar
import com.android.purebilibili.core.theme.AppUiStyle
import com.android.purebilibili.core.theme.LocalAppUiStyle
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * HomeScreen Compose UI 测试
 *
 * 测试覆盖:
 * - 分类标签显示
 * - 视频卡片渲染
 * - 交互响应
 */
@RunWith(AndroidJUnit4::class)
class HomeScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun categoryTabs_shouldDisplayAllCategories() {
        // Given: 显示 CategoryTabRow
        composeTestRule.setContent {
            com.android.purebilibili.feature.home.components.CategoryTabRow(
                categories = listOf("推荐", "热门", "直播", "追番", "影视"),
                selectedIndex = 0,
                onCategorySelected = {}
            )
        }

        // Then: 所有分类应该可见
        composeTestRule.onNodeWithText("推荐").assertIsDisplayed()
        composeTestRule.onNodeWithText("热门").assertIsDisplayed()
        composeTestRule.onNodeWithText("直播").assertIsDisplayed()
    }

    @Test
    fun categoryTab_clickShouldTriggerCallback() {
        val selectedIndex = mutableIntStateOf(0)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalAppUiStyle provides AppUiStyle.MATERIAL3) {
                MaterialTheme {
                    com.android.purebilibili.feature.home.components.CategoryTabRow(
                        categories = listOf("推荐", "热门"),
                        categoryKeys = listOf("RECOMMEND", "POPULAR"),
                        selectedIndex = selectedIndex.intValue,
                        labelMode = 2,
                        forceMaterialUnderline = true,
                        onCategorySelected = { selectedIndex.intValue = it },
                    )
                }
            }
        }
        composeTestRule.onNodeWithText("热门").performTouchInput { click() }
        composeTestRule.waitUntil { selectedIndex.intValue == 1 }
        composeTestRule.runOnIdle {
            assertEquals(1, selectedIndex.intValue)
        }
    }

    @Test
    fun categoryReselection_returnsToTopWithoutSendingRefreshRequest() {
        val channel = Channel<HomeScrollRequest>(Channel.UNLIMITED)
        var reselected = 0
        var selectedIndex = -1
        composeTestRule.setContent {
            CompositionLocalProvider(LocalHomeScrollChannel provides channel) {
                com.android.purebilibili.feature.home.components.CategoryTabRow(
                    categories = listOf("推荐", "热门"),
                    categoryKeys = listOf("RECOMMEND", "POPULAR"),
                    selectedIndex = 0,
                    onCategorySelected = { selectedIndex = it },
                    onCategoryReselected = { reselected++ },
                )
            }
        }
        composeTestRule.onNodeWithText("推荐").performClick()
        composeTestRule.onNodeWithText("推荐").performClick()
        composeTestRule.runOnIdle {
            assertEquals(2, reselected)
            assertEquals(-1, selectedIndex)
            assertTrue(channel.tryReceive().isFailure)
        }
        composeTestRule.onNodeWithText("热门").performClick()
        composeTestRule.runOnIdle {
            assertEquals(1, selectedIndex)
            assertEquals(2, reselected)
        }
        channel.close()
    }

    @Test
    fun bottomNavBar_shouldDisplayAllItems() {
        val visibleItems = listOf(
            BottomNavItem.HOME,
            BottomNavItem.DYNAMIC,
            BottomNavItem.HISTORY,
            BottomNavItem.LISTEN_VIDEO,
            BottomNavItem.PROFILE,
        )
        val labels = mapOf(
            BottomNavItem.HOME.name to "推荐",
            BottomNavItem.DYNAMIC.name to "动态",
            BottomNavItem.HISTORY.name to "历史",
            BottomNavItem.LISTEN_VIDEO.name to "听视频",
            BottomNavItem.PROFILE.name to "我的",
        )

        // Give the component stable labels so the assertion is independent of emulator locale.
        composeTestRule.setContent {
            FrostedBottomBar(
                currentItem = com.android.purebilibili.feature.home.components.BottomNavItem.HOME,
                onItemClick = {},
                visibleItems = visibleItems,
                itemLabels = labels,
                labelMode = 0,
            )
        }

        // The MD3 floating toolbar may show text only for the selected item after measuring the
        // available width. Other destinations remain accessible through their icon descriptions.
        labels.values.forEach { label ->
            composeTestRule.onNode(hasText(label) or hasContentDescription(label)).assertIsDisplayed()
        }
    }
}

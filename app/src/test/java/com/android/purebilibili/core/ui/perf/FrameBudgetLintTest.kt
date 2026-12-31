package com.android.purebilibili.core.ui.perf

import java.io.File
import kotlin.test.assertEquals
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * 帧预算棘轮。
 *
 * 这些不是「风格问题」，每一条都对应一类**已知会吃掉帧预算**的写法。它们在本仓库里
 * 都已有存量，所以这里不做「必须为零」的断言——那只会立刻变红然后被人删掉——
 * 而是**冻结当前数量，只允许减少**。
 *
 * 这条测试要回答的是一个具体的历史问题：近 5 个版本里卡片转场相关 commit 超过 40 条、
 * 多次反复 revert，却没有任何机制阻止「修好一处、又在别处新增一处」。棘轮让新增
 * 变成一个必须在 PR diff 里显式改数字的动作。
 *
 * 不复用 `StyleLintSupport`：那套目前只扫 `feature/`，而这里的问题大量集中在
 * `core/`（`UnifiedBlur`、`ModifierExt`、`Animations` 都在 core）。自带扫描也避免了
 * 与正在进行中的 lint 迁移工作互相踩。
 */
class FrameBudgetLintTest {

    @Test
    fun composedModifiersDoNotGrow() {
        val hits = mainSources().sumOf { it.readText().countOf(COMPOSED) }
        assertRatchet(
            actual = hits,
            limit = MAX_COMPOSED,
            what = "Modifier.composed { }",
            why = "composed{} 没有 equals 实现，Compose 无法比较也无法复用，" +
                "每次重组都要重新执行整个 lambda——官方明确的性能反模式。" +
                "尤其 core/util/Animations.kt 的 animateEnter 是每张卡片一个。" +
                "请迁移到 Modifier.Node，或退一步改成 @Composable 工厂函数 + Modifier.then。",
        )
    }

    @Test
    fun offscreenCompositingDoesNotGrow() {
        val hits = mainSources().sumOf { it.readText().countOf(OFFSCREEN) }
        assertRatchet(
            actual = hits,
            limit = MAX_OFFSCREEN,
            what = "CompositingStrategy.Offscreen",
            why = "每一处都会为整棵子树额外申请一块离屏缓冲并做一次全量合成。" +
                "确实需要 BlendMode.DstIn 遮罩时它是必需的（去掉会出黑边），" +
                "但除此之外应优先考虑不需要离屏的画法。",
        )
    }

    @Test
    fun sharedEffectAndPreferenceCallsDoNotGrow() {
        val callers = mainSources().filterNot { it.invariantPath.contains("/core/store/") }
        val masks = Regex("""\.(?:fadeMaskLayer|fadeScrollableBottom)\s*[(\{]""")
        val readers = Regex("""\bSettingsManager\s*\.\s*playerPreferences\s*\(""")
        // 只数十个页面的调用，不计导入和共享函数自身。
        val maskCalls = callers.filterNot { it.name == "FadeMask.kt" }.sumOf { it.readText().countOf(masks) }
        assertTrue(maskCalls in 1..10, "Expected at most ten fade mask call sites, got $maskCalls")
        assertTrue(callers.sumOf { readers.findAll(it.readText().withoutCommentLines()).count() } in 1..66)
    }

    @Test
    fun hazeSourceInventoryMatchesReviewedSites() {
        val actual = mainSources()
            .mapNotNull { file ->
                val count = file.readText().countOf(HAZE_SOURCE)
                if (count == 0) null else file.pureBilibiliRelativePath() to count
            }
            .toMap()

        assertEquals(
            EXPECTED_HAZE_SOURCE_COUNTS,
            actual,
            "当前源码有33处 hazeSourceCompat，按文件逐处登记。每处都会在消费者工作时记录子树；" +
                "新增时要说明页面和启用条件，消费者不工作时应条件挂载。",
        )
    }

    @Test
    fun blockingReadsInStoreDoNotGrow() {
        val hits = storeSources().sumOf { it.readText().countOf(RUN_BLOCKING) }
        assertRatchet(
            actual = hits,
            limit = MAX_RUN_BLOCKING_IN_STORE,
            what = "core/store 下的 runBlocking",
            why = "设置读取几乎总是发生在首帧路径上，runBlocking 会把 DataStore 的" +
                "首次读盘（冷启下可达 50–150ms）直接压在主线程。" +
                "正确做法是内存缓存优先 + 未命中时返回默认值，由启动协程异步回填。",
        )
    }

    /**
     * 每帧重建 RenderEffect 的守卫。
     *
     * `graphicsLayer` 里直接 `createBlurEffect(...)` 而不比较半径，等于每一帧都新建一个
     * RenderEffect 对象并让底层重新编译着色器。正确写法在
     * `VideoCardTransitionBackgroundPolicy.kt:740` —— 先比较 `lastBlurRadiusPx`，
     * 只有真正变化时才重建。这里以「文件内是否存在半径守卫标识」做近似判定。
     */
    @Test
    fun unguardedBlurEffectFilesDoNotGrow() {
        val offenders = mainSources()
            .map { it to it.readText() }
            .filter { (_, text) -> BLUR_EFFECT.containsMatchIn(text) }
            .filterNot { (_, text) -> hasRadiusGuard(text.withoutCommentLines()) }
            .map { (file, _) -> file.name }

        assertTrue(
            offenders.size <= MAX_UNGUARDED_BLUR_EFFECT_FILES,
            "含 createBlurEffect 但没有半径守卫的文件有 ${offenders.size} 个" +
                "（上限 $MAX_UNGUARDED_BLUR_EFFECT_FILES）：${offenders.sorted()}。" +
                "请参照 VideoCardTransitionBackgroundPolicy 的 lastBlurRadiusPx 写法，" +
                "半径未变化时复用已有 RenderEffect。",
        )
    }

    @Test
    fun infiniteTransitionsDoNotGrow() {
        val hits = mainSources().sumOf { it.readText().countOf(INFINITE_TRANSITION) }
        assertRatchet(
            actual = hits,
            limit = MAX_INFINITE_TRANSITION,
            what = "rememberInfiniteTransition(",
            why = "无限循环动画只要处于组合中就会持续申请帧，即使用户根本看不见。" +
                "新增装饰性循环动画前，先确认它能被动效档位关掉。",
        )
    }

    /**
     * `SettingsManager.*Sync(context)` 家族的调用点棘轮。
     *
     * 这些方法同步读 SharedPreferences。**需要澄清一个常见误解**：`getSharedPreferences`
     * 返回的是进程内缓存实例，值也驻留在内存 map 里——所以并**不是**「每次调用都读一次盘」。
     * 真正的成本有两处：① 进程内**首次**调用会真的读盘，如果发生在主线程就是一次卡顿；
     * ② 之后每次调用是一次 synchronized map 查找，单次极廉价，但放在 composable body
     * 里就会随重组次数线性增长。
     *
     * 因此这条棘轮的目的不是「消灭所有 Sync 调用」，而是**阻止它继续扩散**——
     * 每多一个调用点，就多一个可能落在主线程首帧路径上的地方。
     * 具体哪些调用真的踩在主线程，由刚接入的 debug StrictMode 给出事实，
     * 而不是靠猜。清理时按 StrictMode 的实际报告走，然后把这个数字调小。
     */
    @Test
    fun settingsSyncCallSitesDoNotGrow() {
        val hits = mainSources()
            .filterNot { it.invariantPath.contains("/core/store/") }
            .sumOf { SETTINGS_SYNC_CALL.findAll(it.readText().withoutCommentLines()).count() }

        assertRatchet(
            actual = hits,
            limit = MAX_SETTINGS_SYNC_CALL_SITES,
            what = "core/store 之外的 SettingsManager.*Sync(context) 调用",
            why = "同步设置读取应当收敛为「进程内缓存优先 + 启动时后台预热」。" +
                "项目里已有这个模式的先例（PlayerSettingsCache、各 *_cache SharedPreferences 影子缓存），" +
                "推广即可，不需要发明新机制。",
        )
    }

    @Test
    fun settingsSyncMatcherOnlyCountsSettingsManagerCalls() {
        val sample = """
            SettingsManager.getPrivacyModeSync(context)
            com.android.purebilibili.core.store.SettingsManager
                .getPlayerModeSync(this)
            NetworkProxyStore.getSync(context)
        """.trimIndent()

        assertEquals(2, SETTINGS_SYNC_CALL.findAll(sample).count())
    }

    /**
     * 扫描器自检：确保上面几条不是在空集合上跑绿。
     *
     * 源码文本扫描类守卫最隐蔽的失效方式是「路径变了，一个文件都没扫到，于是全绿」。
     */
    @Test
    fun scannerActuallyReadsSources() {
        assertTrue(mainSources().size > 500, "main 源码只扫到 ${mainSources().size} 个文件，扫描路径可能已失效")
        assertTrue(storeSources().isNotEmpty(), "core/store 下一个文件都没扫到，扫描路径可能已失效")
    }

    private fun assertRatchet(actual: Int, limit: Int, what: String, why: String) {
        assertTrue(
            actual <= limit,
            "「$what」当前 $actual 处，超过冻结上限 $limit 处。\n$why\n" +
                "如果这次改动确实必须新增，请连同上限一起调大，并在 PR 里写明理由——" +
                "这个动作是刻意做得显眼的。",
        )
    }

    /**
     * 只统计代码行，跳过注释行。
     *
     * 这个过滤是被真实事故逼出来的：给 `homeFeedTopVideoFadeMask` 补了一段解释
     * 「为什么这里必须保留 CompositingStrategy.Offscreen」的注释之后，
     * Offscreen 的计数从 2 变成了 3——**写一句解释就让守卫变红**。
     *
     * 这类失效很危险：它把「解释清楚为什么」变成了有代价的事，
     * 长期会训练出「改代码不写注释」的习惯，正好和这些守卫的目的相反。
     */
    private fun String.countOf(pattern: Regex): Int =
        lineSequence()
            .filterNot { line ->
                val trimmed = line.trimStart()
                trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("/*")
            }
            .sumOf { pattern.findAll(it).count() }

    private fun String.withoutCommentLines(): String =
        lineSequence()
            .filterNot { line ->
                val trimmed = line.trimStart()
                trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("/*")
            }
            .joinToString("\n")

    private fun mainSources(): List<File> = cachedMain

    private fun storeSources(): List<File> =
        cachedMain.filter { it.invariantPath.contains("/core/store/") }

    private fun File.pureBilibiliRelativePath(): String {
        val path = invariantPath
        val marker = "com/android/purebilibili/"
        val markerIndex = path.lastIndexOf(marker)
        require(markerIndex >= 0) { "Unexpected main source path: $path" }
        return path.substring(markerIndex + marker.length)
    }

    private companion object {
        val COMPOSED = Regex("""=\s*composed\s*[({]""")
        val OFFSCREEN = Regex("""CompositingStrategy\.Offscreen""")
        // Exclude the extension declaration itself; only registrations consume frame budget.
        val HAZE_SOURCE = Regex("""(?<!fun Modifier)\.hazeSourceCompat\(""")
        val RUN_BLOCKING = Regex("""\brunBlocking\s*[({]""")
        val BLUR_EFFECT = Regex("""createBlurEffect\s*\(""")
        val RADIUS_GUARD = Regex(
            """(?:last\w*(?:Blur)?Radius|cached\w*Radius|\b\w*Radius(?:Px)?\s*!=\s*\w+|effects\.getOrPut\((?:radiusKey|cacheKey)\)|effectsByRadius\.getOrPut\(|(?i:\w*renderEffectCache\.resolve\()|blurEffects\s*=\s*remember\(blurOnChange,\s*(?:motionEnabled,\s*)?density\.density\)|glowEffect\s*=\s*remember\(density,\s*blurEnabled\))""",
        )
        val INFINITE_TRANSITION = Regex("""rememberInfiniteTransition\s*\(""")

        // 限定接收者为 SettingsManager，且首个实参是 context/ctx/this，避免误计
        // NetworkProxyStore.getSync 这类其他设置存储 API。
        val SETTINGS_SYNC_CALL = Regex(
            """\bSettingsManager\s*\.\s*\w+Sync\s*\(\s*(context|ctx|this)\b""",
        )

        // 当前有24个 composed 定义；其中 StaggeredEntrance.kt 是 Focus 自有实现。
        // 保留这个实测基线，后续仍需迁移或证明新增实现的必要性。
        const val MAX_COMPOSED = 24

        // 共享渐隐遮罩后剩下 7 个实现点。另查调用数，防止每个页面都常驻离屏层。
        // 这些调用用于转场快照、反射或 DstIn 渐隐遮罩；上限继续阻止其他代码随意增加离屏层。
        const val MAX_OFFSCREEN = 7
        const val MAX_RUN_BLOCKING_IN_STORE = 1

        // code390 当前的35处 haze source 按文件登记。新增页面源或增加同文件分支时，
        // 要先确认消费者启用条件，再同步更新对应条目。
        val EXPECTED_HAZE_SOURCE_COUNTS = mapOf(
            "core/ui/ImmersiveAppScaffold.kt" to 1,
            "feature/article/ArticleDetailScreen.kt" to 1,
            "feature/bangumi/BangumiScreen.kt" to 1,
            "feature/bangumi/ui/player/BangumiCommentPanel.kt" to 1,
            "feature/dynamic/DynamicScreen.kt" to 2,
            "feature/dynamic/components/DynamicSidebar.kt" to 1,
            "feature/home/HomeScreen.kt" to 1,
            "feature/home/WeeklySeriesScreen.kt" to 1,
            "feature/list/CommonListScreen.kt" to 1,
            "feature/message/ChatScreen.kt" to 1,
            "feature/profile/ProfileScreen.kt" to 3,
            "feature/search/SearchResultPageContent.kt" to 8,
            "feature/search/SearchScreen.kt" to 1,
            // 两个开发者页布局只在 HUD 需要背景采样且已有 hazeState 时挂载。
            "feature/settings/ui/AboutDevelopersHoneycomb.kt" to 2,
            "feature/settings/screen/SettingsTabletShell.kt" to 1,
            "feature/settings/ui/SettingsPageScaffold.kt" to 1,
            "feature/space/SpaceScreen.kt" to 1,
            "feature/video/screen/VideoDetailPhoneContent.kt" to 1,
            "feature/video/ui/overlay/FullscreenPlayerOverlay.kt" to 1,
            "feature/video/ui/section/VideoPlayerSection.kt" to 1,
            "feature/watchlater/WatchLaterScreen.kt" to 1,
            "navigation/AppNavigation.kt" to 1,
        )
        // 17 → 15：删掉 LottieComponents 里两个零调用点的设置页动画头部
        // （含一个 tween(2000) Reverse 无限动画）后的实测值。
        // 15 → 16：骨架屏同步呼吸光（HomeFeedSkeletonCard / ProfileLoadingSkeleton /
        // DynamicFeedSkeletonCard / VideoCardSkeleton / SkeletonComponents）共 5 处
        // 增量在接入棘轮后被逐个添加但未同步调上限，均为可见 skeleton shimmer，
        // 实测 16 处。后续把 skeleton 收敛为单一共享组件时调小。
        // 16 → 17：上游 ContentLoadingSkeletons 的可见 skeleton pulse（搜索/直播等
        // 页面共用），与既有 skeleton 增量同类；收敛 skeleton 时一并调小。
        const val MAX_INFINITE_TRANSITION = 17

        // 播放器共用预热的偏好文件后，其余同步读取收紧到 105 处。
        // 统计范围包含 service、启动和界面代码；调用点总数不代表每处都会阻塞主线程。
        const val MAX_SETTINGS_SYNC_CALL_SITES = 105

        // 半径比较、按半径缓存和 remember 写法都会复用 RenderEffect，因此不计为无守卫文件。
        // 当前无守卫项仅剩 1 个；AmbientGpuBlurPolicy 的固定半径效果按 GPU 模糊作业创建。
        const val MAX_UNGUARDED_BLUR_EFFECT_FILES = 1

        private fun hasRadiusGuard(text: String): Boolean = RADIUS_GUARD.containsMatchIn(text)

        val cachedMain: List<File> by lazy {
            val roots = listOf(
                "src/main/java/com/android/purebilibili",
                "app/src/main/java/com/android/purebilibili",
            )
            val root = roots.map { File(it) }.firstOrNull { it.isDirectory }
                ?: error("找不到 main 源码根目录，cwd=" + File(".").absoluteFile.canonicalPath)
            root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        }

        val File.invariantPath: String get() = path.replace('\\', '/')
    }
}

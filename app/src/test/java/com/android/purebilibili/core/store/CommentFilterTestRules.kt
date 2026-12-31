package com.android.purebilibili.core.store

import io.mockk.every
import io.mockk.mockkObject
import kotlinx.coroutines.flow.MutableStateFlow

/** 本地单测不会启动 Application。提供已加载的空规则，让真实过滤和分页逻辑处理每次更新。 */
internal fun installCommentFilterTestRules() {
    mockkObject(ContentFilterRules)
    val initial = ContentFilterSnapshot()
    every { ContentFilterRules.commentSnapshots } returns MutableStateFlow(initial)
    every { ContentFilterRules.current } returns MutableStateFlow(initial)
}

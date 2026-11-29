package im.yunluo7.hikaria.ui.screens

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable

// 这些包装函数刻意不使用 inline：它们把超大 Composable 的内容拆成独立的 JVM 方法，
// 避免单个方法超出 ART 的 JIT 编译指令上限（超限后只能解释执行，导致严重卡顿）。

@Composable
internal fun NonInlineSection(content: @Composable () -> Unit) {
    content()
}

@Composable
internal fun BoxScope.NonInlineBoxSection(content: @Composable BoxScope.() -> Unit) {
    content()
}

@Composable
internal fun ColumnScope.NonInlineColumnSection(content: @Composable ColumnScope.() -> Unit) {
    content()
}

package com.yunx.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.yunx.app.data.update.MacUpdateAvailability
import com.yunx.app.data.update.MacUpdateException
import com.yunx.app.data.update.MacUpdater
import com.yunx.app.data.update.UpdateChecker
import com.yunx.app.ui.QuitRequest
import com.yunx.app.util.DesktopActions
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private sealed interface MacUpdateState {
    data object Idle : MacUpdateState
    data class Working(val downloaded: Long, val total: Long) : MacUpdateState
    data object Ready : MacUpdateState
    data class Failed(val message: String) : MacUpdateState
}

/** 更新弹窗里的「更新并重启」。关闭弹窗会取消下载，不会在后台突然重启。 */
@Composable
internal fun MacUpdateSection(asset: UpdateChecker.Asset, tag: String) {
    when (val availability = MacUpdater.availability) {
        is MacUpdateAvailability.Available -> MacUpdateControls(availability.updater, asset, tag)
        is MacUpdateAvailability.Unavailable -> HintText(availability.reason)
    }
}

@Composable
private fun MacUpdateControls(updater: MacUpdater, asset: UpdateChecker.Asset, tag: String) {
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<Job?>(null) }
    var state by remember { mutableStateOf(initialState(updater, tag)) }
    val restart = {
        updater.requestRelaunch(true)
        QuitRequest.request()
    }
    val start = {
        state = MacUpdateState.Working(0L, asset.size)
        job = scope.launch {
            try {
                updater.prepare(asset, tag, MacUpdater.downloadUrls(asset)) { done, total ->
                    // 回调来自下载线程；切回界面线程，取消后就不会再改状态
                    launch { state = MacUpdateState.Working(done, total) }
                }
                state = MacUpdateState.Ready
                // 窗口已隐藏到菜单栏或最小化：不突然重启，等用户回来点「重启并更新」
                if (DesktopActions.isMainWindowShowing()) restart()
            } catch (e: MacUpdateException) {
                state = MacUpdateState.Failed(e.message.orEmpty())
            }
        }
    }
    val cancel = {
        job?.cancel()
        state = MacUpdateState.Idle
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        when (val current = state) {
            MacUpdateState.Idle -> Button(onClick = { start() }) { Text("更新并重启") }
            is MacUpdateState.Working -> WorkingContent(current, onCancel = { cancel() })
            MacUpdateState.Ready -> {
                Button(onClick = { restart() }) { Text("重启并更新") }
                HintText("新版本已准备好，也会在下次退出云析时安装。")
            }
            is MacUpdateState.Failed -> {
                HintText(current.message, MaterialTheme.colorScheme.error)
                Button(onClick = { start() }) { Text("重试") }
            }
        }
    }
}

private fun initialState(updater: MacUpdater, tag: String): MacUpdateState = when {
    updater.readyTag == tag -> MacUpdateState.Ready
    updater.consumeLastFailure() -> MacUpdateState.Failed("上次更新没有完成，已保留原来的版本")
    else -> MacUpdateState.Idle
}

@Composable
private fun WorkingContent(state: MacUpdateState.Working, onCancel: () -> Unit) {
    val fraction = if (state.total > 0) state.downloaded.toFloat() / state.total else 0f
    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
    Spacer(modifier = Modifier.height(4.dp))
    HintText(if (fraction < 1f) "正在下载 ${(fraction * 100).toInt()}%" else "正在检查新版本…")
    TextButton(onClick = onCancel) { Text("取消") }
}

@Composable
private fun HintText(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text = text, style = MaterialTheme.typography.bodySmall, color = color)
}

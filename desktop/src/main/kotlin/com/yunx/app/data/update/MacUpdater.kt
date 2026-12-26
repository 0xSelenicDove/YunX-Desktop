package com.yunx.app.data.update

import com.yunx.app.AppContext
import com.yunx.app.data.network.GitHubMirror
import com.yunx.app.data.network.HttpClients
import com.yunx.app.data.prefs.SettingsRepository
import com.yunx.app.data.security.MacKeychain
import com.yunx.app.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** 自动更新失败；[message] 直接展示给用户 */
class MacUpdateException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** 当前安装位置能否自动更新；[Unavailable] 带有给用户看的原因 */
sealed interface MacUpdateAvailability {
    data class Available(val updater: MacUpdater) : MacUpdateAvailability
    data class Unavailable(val reason: String) : MacUpdateAvailability
}

/**
 * macOS 自动更新：下载磁盘映像 → 校验 → 把新版本放到应用旁边的暂存目录 → 应用退出后由脚本替换。
 *
 * ★ 安装包可能来自第三方镜像站，所以只认 GitHub API 直接给出的 SHA-256；没有摘要就拒绝安装。
 */
class MacUpdater internal constructor(
    /** 已安装的 `YunX-Desktop.app` */
    private val app: File,
    private val workDir: File,
    private val opener: String = "/usr/bin/open",
    private val client: () -> OkHttpClient
) {
    private val staging = File(app.parentFile, STAGING_DIR)
    private val failedMarker = File(workDir, "failed")

    /** 取消后马上重试时，等上一次清理完再开始 */
    private val prepareLock = Mutex()

    /** 已准备好、等待应用退出后安装的版本（发布标签）；没有时为 null */
    @Volatile
    var readyTag: String? = null
        private set

    @Volatile
    private var relaunch = false

    /**
     * 下载并校验 [asset]，把新版本放进暂存目录。取消或失败时不会改动已安装的应用。
     * @param urls 依次尝试的下载地址；某个地址下载失败或内容不符时换下一个
     */
    suspend fun prepare(
        asset: UpdateChecker.Asset,
        tag: String,
        urls: List<String>,
        onProgress: (downloaded: Long, total: Long) -> Unit
    ) {
        try {
            withContext(Dispatchers.IO) { prepareLocked(asset, tag, urls, onProgress) }
        } catch (e: CancellationException) {
            // 刚准备好就被取消：不能留到下次退出时安装
            withContext(NonCancellable + Dispatchers.IO) { discard(tag) }
            throw e
        }
    }

    private suspend fun discard(tag: String) = prepareLock.withLock {
        if (readyTag == tag) {
            readyTag = null
            staging.deleteRecursively()
        }
    }

    private suspend fun prepareLocked(
        asset: UpdateChecker.Asset,
        tag: String,
        urls: List<String>,
        onProgress: (Long, Long) -> Unit
    ) {
        val digest = asset.sha256 ?: throw MacUpdateException("这个版本没有提供校验值，请手动下载更新")
        prepareLock.withLock {
            readyTag = null
            workDir.mkdirs()
            failedMarker.delete()
            val image = File(workDir, "update.dmg")
            try {
                download(urls, image, digest, asset.size, onProgress)
                stage(image, UpdateChecker.baseVersion(tag))
                currentCoroutineContext().ensureActive()
                readyTag = tag
            } catch (e: IOException) {
                throw MacUpdateException("准备更新失败：${e.message}", e)
            } finally {
                image.delete()
                if (readyTag == null) staging.deleteRecursively()
            }
        }
    }

    private suspend fun download(
        urls: List<String>,
        target: File,
        digest: String,
        size: Long,
        onProgress: (Long, Long) -> Unit
    ) {
        var lastError = MacUpdateException("没有可用的下载地址")
        for (url in urls.distinct()) {
            lastError = try {
                if (downloadFrom(url, target, size, onProgress) == digest) return
                MacUpdateException("安装包校验不通过，已停止更新")
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive()
                MacUpdateException("下载更新失败，请检查网络", e)
            }
            Log.w(TAG, "更新包下载失败：${lastError.message} ${lastError.cause?.message.orEmpty()}")
        }
        throw lastError
    }

    /** @return 下载内容的 SHA-256（小写十六进制） */
    private suspend fun downloadFrom(
        url: String,
        target: File,
        size: Long,
        onProgress: (Long, Long) -> Unit
    ): String = coroutineScope {
        val request = Request.Builder().url(url).header("User-Agent", "YunX-Desktop").build()
        val sha = MessageDigest.getInstance("SHA-256")
        val call = client().newCall(request)
        // 网络卡住时 read 不响应协程取消，要直接断开连接
        val canceller = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                call.cancel()
            }
        }
        call.execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val body = response.body ?: throw IOException("响应体为空")
            val total = size.takeIf { it > 0 } ?: body.contentLength()
            var downloaded = 0L
            target.outputStream().use { output ->
                body.byteStream().use { input ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        sha.update(buffer, 0, read)
                        downloaded += read
                        if (size > 0 && downloaded > size) throw IOException("内容比预期的大")
                        onProgress(downloaded, total)
                    }
                }
            }
        }
        canceller.cancel()
        sha.digest().joinToString("") { "%02x".format(it) }
    }

    /** 挂载映像，把里面的应用复制到暂存目录并检查 */
    private fun stage(image: File, expectedVersion: String) {
        val mount = File(workDir, "mount")
        // 上次异常退出可能留下挂载点
        if (mount.exists()) runCatching { run("/usr/bin/hdiutil", "detach", "-force", mount.path) }
        mount.mkdirs()
        run("/usr/bin/hdiutil", "attach", "-nobrowse", "-readonly", "-noautoopen", "-mountpoint", mount.path, image.path)
        try {
            staging.deleteRecursively()
            if (!staging.mkdirs()) throw MacUpdateException("无法写入「${app.parent}」，请手动更新")
            val staged = File(staging, "new.app")
            run("/usr/bin/ditto", File(mount, APP_NAME).path, staged.path)
            verifyApp(staged, expectedVersion)
        } finally {
            runCatching { run("/usr/bin/hdiutil", "detach", "-force", mount.path) }
                .onFailure { Log.w(TAG, "卸载更新映像失败：${it.message}") }
            mount.delete()
        }
    }

    private fun verifyApp(staged: File, expectedVersion: String) {
        run("/usr/bin/codesign", "--verify", "--deep", "--strict", staged.path)
        val id = plistValue(staged, "CFBundleIdentifier")
        val version = plistValue(staged, "CFBundleShortVersionString")
        if (id != BUNDLE_ID || version != expectedVersion) {
            throw MacUpdateException("安装包里的应用不是预期的版本（$id $version），已停止更新")
        }
    }

    private fun plistValue(bundle: File, key: String): String =
        run("/usr/bin/plutil", "-extract", key, "raw", File(bundle, "Contents/Info.plist").path).trim()

    private fun run(vararg command: String): String {
        val log = File.createTempFile("yunx-update", ".log")
        try {
            val process = ProcessBuilder(*command).redirectErrorStream(true).redirectOutput(log).start()
            if (!process.waitFor(COMMAND_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                throw MacUpdateException("准备更新超时")
            }
            val output = log.readText()
            if (process.exitValue() != 0) {
                Log.e(TAG, "${command.first()} 失败（${process.exitValue()}）：$output")
                throw MacUpdateException("新版本没有通过检查，已停止更新")
            }
            return output
        } finally {
            log.delete()
        }
    }

    /** 安装后是否重新打开。用户取消退出时传 false：更新留到下次退出时安装，不再自动打开 */
    fun requestRelaunch(enabled: Boolean) {
        relaunch = enabled
    }

    /** 在退出钩子里调用：启动脚本，等本进程结束后替换应用 */
    fun installAfterExit(
        pid: Long = ProcessHandle.current().pid(),
        dataDir: String? = System.getenv(DATA_DIR_ENV)
    ): Process? {
        if (readyTag == null) return null
        // 脚本放在工作目录：替换时旧的 .app 会被移走，不能从里面运行
        val script = File(workDir, SCRIPT)
        val source = MacUpdater::class.java.getResourceAsStream("/$SCRIPT") ?: throw IOException("缺少 $SCRIPT")
        source.use { input -> script.outputStream().use { input.copyTo(it) } }
        val command = listOf(
            "/bin/sh", script.path, pid.toString(), app.path, staging.path, failedMarker.path,
            opener, if (relaunch) "1" else "0", dataDir.orEmpty()
        )
        return ProcessBuilder(command)
            .directory(workDir)
            .redirectErrorStream(true)
            .redirectOutput(File(workDir, "install.log"))
            .start()
    }

    /** 上次替换失败时返回 true（只报告一次） */
    fun consumeLastFailure(): Boolean = failedMarker.exists() && failedMarker.delete()

    companion object {
        private const val TAG = "YunX-MacUpdate"
        private const val APP_NAME = "YunX-Desktop.app"
        private const val BUNDLE_ID = "com.yunx.desktop"
        private const val STAGING_DIR = ".YunX-Desktop-update"
        private const val SCRIPT = "mac-update.sh"
        private const val DATA_DIR_ENV = "YUNX_DESKTOP_DATA_DIR"
        private const val BUFFER_SIZE = 256 * 1024
        private const val COMMAND_TIMEOUT_SECONDS = 180L

        val availability: MacUpdateAvailability by lazy {
            val app = if (MacKeychain.isMac) bundleOf(System.getProperty("jpackage.app-path")) else null
            val userDirs = listOfNotNull(
                AppContext.dataDir, AppContext.dbDir, AppContext.cacheDir,
                SettingsRepository().downloadDirUri?.let(::File), AppContext.appDataDirPreset()
            )
            val reason = unavailableReason(app, userDirs)
            if (app == null || reason != null) {
                MacUpdateAvailability.Unavailable(reason.orEmpty())
            } else {
                // 不用可配置的缓存目录：它可能在其他用户也能写的位置，校验过的文件会被调换
                val workDir = File(System.getProperty("user.home"), "Library/Caches/$BUNDLE_ID/update")
                MacUpdateAvailability.Available(MacUpdater(app, workDir) { HttpClients.downloadClient() })
            }
        }

        /** 当前应用的更新器；不能自动更新时为 null */
        fun current(): MacUpdater? = (availability as? MacUpdateAvailability.Available)?.updater

        internal fun bundleOf(launcherPath: String?): File? {
            val bundle = launcherPath?.let(::File)?.parentFile?.parentFile?.parentFile ?: return null
            return bundle.takeIf { it.name.endsWith(".app") && it.isDirectory }
        }

        internal fun unavailableReason(app: File?, userDirs: List<File>): String? = when {
            app == null -> "当前不是从安装好的应用运行，请手动更新"
            app.path.contains("/AppTranslocation/") || app.path.startsWith("/Volumes/") ->
                "请先把 YunX-Desktop 拖进「应用程序」再打开，之后就能自动更新"
            // 替换应用会连同里面的数据一起删掉
            userDirs.any { it.exists() && it.canonicalFile.startsWith(app.canonicalFile) } ->
                "你的数据保存在应用内部，更新会把它删掉。请先在「设置 → 储存目录」改到其他位置"
            !Files.isWritable(app.parentFile.toPath()) || !Files.isWritable(app.toPath()) ->
                "没有权限替换「${app.parent}」里的应用，请手动更新"
            else -> null
        }

        /** 镜像站优先（国内直连 GitHub 慢），内容由摘要保证 */
        fun downloadUrls(asset: UpdateChecker.Asset): List<String> =
            listOf(UpdateChecker.mirrorUrl(asset.downloadUrl, GitHubMirror.activePrefix()), asset.downloadUrl)
    }
}

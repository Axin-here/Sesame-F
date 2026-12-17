package io.github.daqinshihuang.sesame.ui.theme

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import io.github.daqinshihuang.sesame.BuildConfig
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** 已解压校验、等待确认覆盖的导入结果；commit 或 discard 二选一 */
class PreparedThemeImport internal constructor(
    val theme: ThemePackage,
    internal val tempDir: File,
    val replacesExisting: Boolean
) {
    internal var consumed = false
}

/**
 * 主题包存储：应用私有目录、zip 安全解压导入、导出与删除。
 * 主题目录固定在 filesDir/app_themes/<id>/，不占 APK 体积、不需要存储权限。
 */
object ThemeStore {
    private const val THEMES_DIR_NAME = "app_themes"
    private const val THEME_JSON_NAME = "theme.json"
    private const val MAX_ENTRIES = 16
    private const val MAX_JSON_BYTES = 128L * 1024
    private const val MAX_IMAGE_BYTES = 8L * 1024 * 1024
    private const val MAX_TOTAL_UNCOMPRESSED_BYTES = 30L * 1024 * 1024
    private const val MAX_IMAGE_DIMENSION = 4096
    private const val MAX_IMAGE_PIXELS = 12L * 1024 * 1024
    private const val CLASSIC_TEMPLATE_ID = "classic-template"
    private val ID_REGEX = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,39}$")

    fun themesDir(context: Context): File = File(context.applicationContext.filesDir, THEMES_DIR_NAME)

    /** 列出已安装主题；损坏/不合法的目录直接忽略 */
    fun listInstalled(
        context: Context,
        appVersion: String = BuildConfig.VERSION_NAME
    ): List<ThemePackage> {
        val root = themesDir(context)
        val dirs = root.listFiles()
            ?.filter { it.isDirectory && !it.name.startsWith(".") }
            ?: return emptyList()
        return dirs.mapNotNull { dir ->
            try {
                parseThemeDir(dir, appVersion)
            } catch (t: Throwable) {
                null
            }
        }.sortedWith(compareBy({ it.name.lowercase(Locale.ROOT) }, { it.id }))
    }

    fun readInstalled(
        context: Context,
        id: String,
        appVersion: String = BuildConfig.VERSION_NAME
    ): ThemePackage? {
        if (!ID_REGEX.matches(id) || id.equals(THEME_ID_CLASSIC, true)) return null
        val dir = File(themesDir(context), id)
        if (!dir.isDirectory) return null
        return try {
            parseThemeDir(dir, appVersion)
        } catch (t: Throwable) {
            null
        }
    }

    /**
     * 解压并校验主题包到临时目录，返回待提交结果。
     * 不直接覆盖已安装主题；由调用方在用户确认后 commitImport，或 discardImport 清理。
     */
    fun prepareImport(
        context: Context,
        uri: Uri,
        appVersion: String = BuildConfig.VERSION_NAME
    ): PreparedThemeImport {
        val root = themesDir(context)
        if (!root.exists() && !root.mkdirs()) throw ThemeImportException("无法创建主题目录")
        val tempDir = File(root, ".tmp-${UUID.randomUUID()}")
        if (!tempDir.mkdirs()) throw ThemeImportException("无法创建临时目录")
        try {
            context.contentResolver.openInputStream(uri)?.use { raw ->
                extractZip(raw, tempDir)
            } ?: throw ThemeImportException("无法读取所选文件")

            val jsonFile = File(tempDir, THEME_JSON_NAME)
            if (!jsonFile.isFile) throw ThemeImportException("主题包缺少 theme.json")

            val parsed = ThemeParser.parse(jsonFile.readText(Charsets.UTF_8), appVersion)
            var previewName = parsed.preview
            if (previewName == null) {
                val autoPreview = tempDir.listFiles()?.firstOrNull {
                    it.isFile && it.name.startsWith("preview.", ignoreCase = true) &&
                        ThemeParser.isSafeAssetName(it.name)
                }
                if (autoPreview != null) previewName = autoPreview.name
            }
            val withPreview = parsed.copy(preview = previewName)

            val referenced = listOfNotNull(
                withPreview.backgroundLight,
                withPreview.backgroundDark,
                withPreview.preview
            ).distinct()
            for (name in referenced) {
                if (!File(tempDir, name).isFile) throw ThemeImportException("主题包缺少引用的文件：$name")
            }
            withPreview.backgroundLight?.let { validateImage(File(tempDir, it), "浅色背景图") }
            withPreview.backgroundDark?.let { validateImage(File(tempDir, it), "深色背景图") }
            withPreview.preview?.let { validateImage(File(tempDir, it), "预览图") }

            val allFiles = tempDir.listFiles()?.filter { it.isFile }.orEmpty()
            val unreferenced = allFiles.firstOrNull { it.name != THEME_JSON_NAME && it.name !in referenced }
            if (unreferenced != null) {
                throw ThemeImportException("主题包包含未引用的文件：${unreferenced.name}")
            }

            val theme = withPreview.copy(dirPath = tempDir.absolutePath)
            val replaces = File(root, theme.id).exists()
            return PreparedThemeImport(theme, tempDir, replaces)
        } catch (t: Throwable) {
            tempDir.deleteRecursively()
            if (t is ThemeImportException) throw t
            throw ThemeImportException("主题包读取失败：${t.message ?: t.javaClass.simpleName}")
        }
    }

    /** 把已校验的临时目录原子替换到正式主题目录 */
    fun commitImport(context: Context, prepared: PreparedThemeImport): ThemePackage {
        if (prepared.consumed) throw ThemeImportException("该导入已处理")
        prepared.consumed = true
        val root = themesDir(context)
        if (!root.exists()) root.mkdirs()
        val finalDir = File(root, prepared.theme.id)
        val backupDir = File(root, ".old-${UUID.randomUUID()}")
        var movedOld = false
        try {
            if (finalDir.exists()) {
                if (!finalDir.renameTo(backupDir)) throw ThemeImportException("替换旧主题失败")
                movedOld = true
            }
            if (!prepared.tempDir.renameTo(finalDir)) {
                if (movedOld) backupDir.renameTo(finalDir)
                throw ThemeImportException("保存主题失败")
            }
            if (movedOld) backupDir.deleteRecursively()
            return prepared.theme.copy(dirPath = finalDir.absolutePath)
        } catch (t: Throwable) {
            prepared.tempDir.deleteRecursively()
            if (movedOld && !finalDir.exists() && backupDir.exists()) backupDir.renameTo(finalDir)
            if (t is ThemeImportException) throw t
            throw ThemeImportException("保存主题失败：${t.message ?: t.javaClass.simpleName}")
        }
    }

    /** 放弃未提交的导入，清理临时目录 */
    fun discardImport(prepared: PreparedThemeImport) {
        if (prepared.consumed) return
        prepared.consumed = true
        prepared.tempDir.deleteRecursively()
    }

    fun deleteInstalled(context: Context, id: String): Boolean {
        if (!ID_REGEX.matches(id) || id.equals(THEME_ID_CLASSIC, true)) return false
        val dir = File(themesDir(context), id)
        if (!dir.exists()) return false
        return dir.deleteRecursively()
    }

    /** 导出主题包为 .sftheme（zip）；经典主题导出为模板包 */
    fun exportTheme(context: Context, pkg: ThemePackage, outputUri: Uri) {
        val exportPkg: ThemePackage
        val filesToZip: List<Pair<String, File>>
        if (pkg.isClassic) {
            exportPkg = pkg.copy(
                id = CLASSIC_TEMPLATE_ID,
                name = "经典模板",
                description = "由内置经典主题导出的完整模板，可修改 colors/style/settings/background 后重新导入",
                settings = pkg.effectiveSettings(),
                builtIn = false,
                dirPath = null
            )
            filesToZip = emptyList()
        } else {
            exportPkg = pkg.copy(builtIn = false, dirPath = null)
            filesToZip = listOfNotNull(pkg.backgroundLight, pkg.backgroundDark, pkg.preview)
                .distinct()
                .mapNotNull { name ->
                    val file = pkg.resolveFile(name)
                    if (file != null && file.isFile) name to file else null
                }
        }
        val out = context.contentResolver.openOutputStream(outputUri)
            ?: throw ThemeImportException("无法写入所选文件")
        BufferedOutputStream(out).use { buffered ->
            ZipOutputStream(buffered).use { zip ->
                zip.putNextEntry(ZipEntry(THEME_JSON_NAME))
                zip.write(ThemeParser.toJson(exportPkg).toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                for ((name, file) in filesToZip) {
                    zip.putNextEntry(ZipEntry(name))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
    }

    fun suggestedExportFileName(pkg: ThemePackage): String {
        val base = if (pkg.isClassic) "经典模板" else pkg.name
        val safe = base
            .replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")
            .trim('_')
            .ifEmpty { "theme" }
            .take(40)
        return "$safe.sftheme"
    }

    private fun parseThemeDir(dir: File, appVersion: String): ThemePackage? {
        val jsonFile = File(dir, THEME_JSON_NAME)
        if (!jsonFile.isFile) return null
        if (jsonFile.length() > MAX_JSON_BYTES) return null
        val parsed = ThemeParser.parse(jsonFile.readText(Charsets.UTF_8), appVersion)
        if (parsed.id != dir.name) return null
        return parsed.copy(dirPath = dir.absolutePath)
    }

    private fun extractZip(input: InputStream, tempDir: File) {
        val seenNames = HashSet<String>()
        var entries = 0
        var totalBytes = 0L
        var sawThemeJson = false
        val zip = ZipInputStream(BufferedInputStream(input, 16 * 1024))
        try {
            while (true) {
                val entry = zip.nextEntry ?: break
                entries++
                if (entries > MAX_ENTRIES) throw ThemeImportException("主题包文件数量过多（上限 $MAX_ENTRIES 个）")
                val name = entry.name
                if (entry.isDirectory || name.endsWith("/")) {
                    zip.closeEntry()
                    continue
                }
                if (name != THEME_JSON_NAME && !ThemeParser.isSafeAssetName(name)) {
                    throw ThemeImportException("主题包包含不允许的文件：$name")
                }
                if (!seenNames.add(name)) throw ThemeImportException("主题包存在重名文件：$name")
                if (name == THEME_JSON_NAME) sawThemeJson = true
                val perFileLimit = if (name == THEME_JSON_NAME) MAX_JSON_BYTES else MAX_IMAGE_BYTES
                val target = File(tempDir, name)
                totalBytes = copyWithLimit(zip, target, perFileLimit, totalBytes)
                zip.closeEntry()
            }
        } finally {
            runCatching { zip.close() }
        }
        if (!sawThemeJson) throw ThemeImportException("主题包缺少 theme.json")
    }

    private fun copyWithLimit(
        input: InputStream,
        target: File,
        perFileLimit: Long,
        totalUsed: Long
    ): Long {
        var total = totalUsed
        var written = 0L
        target.outputStream().buffered().use { out ->
            val buffer = ByteArray(8192)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                written += read
                if (written > perFileLimit) {
                    throw ThemeImportException("${target.name} 超过大小上限（${perFileLimit / 1024}KB）")
                }
                total += read
                if (total > MAX_TOTAL_UNCOMPRESSED_BYTES) {
                    throw ThemeImportException("主题包解压后总大小超过上限（${MAX_TOTAL_UNCOMPRESSED_BYTES / 1024 / 1024}MB）")
                }
                out.write(buffer, 0, read)
            }
        }
        return total
    }

    private fun validateImage(file: File, label: String) {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        try {
            BitmapFactory.decodeFile(file.absolutePath, opts)
        } catch (t: Throwable) {
            throw ThemeImportException("$label 无法解码")
        }
        val width = opts.outWidth
        val height = opts.outHeight
        if (width <= 0 || height <= 0) throw ThemeImportException("$label 不是有效图片")
        if (width > MAX_IMAGE_DIMENSION || height > MAX_IMAGE_DIMENSION ||
            width.toLong() * height.toLong() > MAX_IMAGE_PIXELS
        ) {
            throw ThemeImportException("$label 尺寸过大（上限 4096×4096 且不超过 1200 万像素）")
        }
    }
}

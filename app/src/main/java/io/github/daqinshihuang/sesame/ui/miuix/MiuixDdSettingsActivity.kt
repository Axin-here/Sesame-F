package io.github.daqinshihuang.sesame.ui.miuix

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.daqinshihuang.sesame.dingtalk.DdConfigV2
import io.github.daqinshihuang.sesame.dingtalk.DdHostEntry
import io.github.daqinshihuang.sesame.util.FileUtil
import io.github.daqinshihuang.sesame.util.JsonUtil
import io.github.daqinshihuang.sesame.util.ToastUtil
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 钉钉（贴贴）配置页：与支付宝配置页同构——顶栏导入/导出/删除 + 搜索框 + 分组目录，
 * 点分组进入三级字段页。userId 为空表示「默认」配置，非空表示某个钉钉账号的独立配置。
 */
class MiuixDdSettingsActivity : MiuixBaseActivity() {

    companion object {
        const val EXTRA_USER_ID = "ddUserId"
    }

    private var userId: String? = null
    private var config: DdConfigV2? = null

    /** 保存失败时置为 true，驱动页面显示权限提示 */
    val saveFailed = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        userId = intent.getStringExtra(EXTRA_USER_ID)
        // 存储权限缺失时 load 可能抛异常：仍展示默认配置，让用户可以先配置再授权
        config = runCatching { DdConfigV2.load(userId) }.getOrNull()
            ?: runCatching { DdConfigV2() }.getOrNull()
        setAppContent { DdSettingsContent(this, config, userId) }
    }

    override fun onBackPressed() {
        save()
        super.onBackPressed()
    }

    fun saveAndFinish() {
        save()
        finish()
    }

    /** 供页面内即时提交（账号绑定、群配置等）使用，不关闭页面。 */
    fun persist() {
        save()
    }

    /** 静默落盘：仅跳转群页前使用，避免每次进入都弹提示。 */
    fun persistSilent() {
        save(showToast = false)
    }

    /** 配置文件位置：默认配置与账号独立配置分开 */
    fun configFile(): File =
        if (userId.isNullOrEmpty()) DdConfigV2.getDefaultFile() else DdConfigV2.getUserConfigFile(userId!!)

    fun save(showToast: Boolean = true): Boolean {
        val target = config ?: return false
        val ok = runCatching { target.save(userId) }.getOrDefault(false)
        // 与 GR 一致：保存后通知钉钉进程重载配置，否则要等进程重启才生效
        if (ok) {
            saveFailed.value = false
            runCatching {
                sendBroadcast(
                    Intent(DdHostEntry.ACTION_RELOAD).setPackage(DdHostEntry.PACKAGE_NAME)
                )
            }
        } else {
            saveFailed.value = true
        }
        if (showToast) {
            ToastUtil.show(this, if (ok) "保存成功！" else "保存失败，改动未落盘")
        }
        return ok
    }
}

/** 导出文件名：钉钉-账号vMMdd.json */
private fun ddExportFileName(userId: String?): String {
    val date = SimpleDateFormat("MMdd", Locale.ROOT).format(Date())
    val account = if (userId.isNullOrEmpty()) "默认" else userId
    return "钉钉配置-$account-$date.json"
}

@Composable
private fun DdSettingsContent(
    activity: MiuixDdSettingsActivity,
    config: DdConfigV2?,
    userId: String?
) {
    val context = LocalContext.current
    var showDeleteDialog by remember { mutableStateOf(false) }

    // 导出：把当前账号的 config_v2.json 复制到用户选择的文件
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val file = activity.configFile()
        try {
            context.contentResolver.openOutputStream(uri)?.use { os ->
                file.inputStream().use { it.copyTo(os) }
            }
            ToastUtil.show(context, "导出成功！")
        } catch (e: Exception) {
            ToastUtil.show(context, "导出失败！")
        }
    }
    // 导入：校验 JSON 结构后再覆盖，成功后重建页面让新配置生效
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val text = context.contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() }
            if (text.isNullOrBlank()) throw IllegalArgumentException("empty config")
            val node = JsonUtil.toNode(text) as? com.fasterxml.jackson.databind.JsonNode
            // 钉钉配置的顶层结构里必须含 fields，挡掉误选的支付宝配置或其它 JSON
            if (node?.has("fields") != true) throw IllegalArgumentException("not a dd config json")
            if (!FileUtil.write2File(text, activity.configFile())) {
                throw IllegalStateException("write config failed")
            }
            runCatching {
                activity.sendBroadcast(
                    Intent(DdHostEntry.ACTION_RELOAD).setPackage(DdHostEntry.PACKAGE_NAME)
                )
            }
            ToastUtil.show(context, "导入成功！")
            activity.recreate()
        } catch (e: Exception) {
            ToastUtil.show(context, "导入失败！")
        }
    }

    Scaffold(
        topBar = {
            LogTopBar(
                title = if (userId.isNullOrEmpty()) "钉钉配置 · 默认" else "钉钉配置 · $userId",
                onBack = { activity.saveAndFinish() },
                onImport = { importLauncher.launch("*/*") },
                onExport = { exportLauncher.launch(ddExportFileName(userId)) },
                onClear = { showDeleteDialog = true }
            )
        },
        containerColor = MiuixTheme.colorScheme.surface
    ) { padding ->
        var searchQuery by remember { mutableStateOf("") }
        val query = searchQuery.trim()
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassSearchField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.weight(1f),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "搜索",
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(start = 12.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            Text(
                                "×",
                                fontSize = 16.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(end = 12.dp).clickable { searchQuery = "" }
                            )
                        }
                    }
                )
            }

            // 权限提示：保存失败时告知用户需要授权
            val showPermissionTip by activity.saveFailed
            if (showPermissionTip) {
                SmallTitle(text = "提示")
                CardColumn {
                    Text(
                        text = "当前未授予「所有文件访问权限」，配置修改可能无法保存。请在模块首页完成授权。",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.fillMaxWidth().padding(16.dp)
                    )
                }
                Spacer(Modifier.height(8.dp))
            }

            if (config == null) {
                SmallTitle(text = "无法读取钉钉配置")
                Text(
                    text = "请先在模块首页授予「所有文件访问权限」，否则无法读写钉钉配置目录。",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                )
                return@Column
            }

            if (query.isNotEmpty()) {
                // 搜索结果：直接跳到命中的分组页并带上搜索词
                val hits = remember(query) {
                    val list = ArrayList<Pair<DdSection, String>>()
                    ddSections().forEach { section ->
                        section.codes.forEach fieldLoop@{ code ->
                            val field = config.get(code) ?: return@fieldLoop
                            val matched = field.name?.contains(query, ignoreCase = true) == true
                                || code.contains(query, ignoreCase = true)
                                || field.description?.contains(query, ignoreCase = true) == true
                            if (matched) list.add(section to code)
                        }
                    }
                    list
                }
                if (hits.isEmpty()) {
                    SmallTitle(text = "无匹配字段")
                } else {
                    CardColumn {
                        hits.forEach { (section, code) ->
                            val field = config.get(code)
                            ArrowPreference(
                                title = field?.name ?: code,
                                summary = section.label,
                                onClick = {
                                    activity.persistSilent()
                                    activity.startActivity(
                                        Intent(activity, MiuixDdGroupFieldsActivity::class.java).apply {
                                            putExtra(MiuixDdGroupFieldsActivity.EXTRA_USER_ID, userId)
                                            putExtra(MiuixDdGroupFieldsActivity.EXTRA_SECTION, section.code)
                                            putExtra(
                                                MiuixDdGroupFieldsActivity.EXTRA_SEARCH_QUERY,
                                                field?.name ?: code
                                            )
                                        }
                                    )
                                }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            } else {
                SmallTitle(text = "配置分组")
                CardColumn {
                    ddSections().forEach { section ->
                        ArrowPreference(
                            title = section.label,
                            summary = section.summary,
                            onClick = {
                                activity.persistSilent()
                                activity.startActivity(
                                    Intent(activity, MiuixDdGroupFieldsActivity::class.java).apply {
                                        putExtra(MiuixDdGroupFieldsActivity.EXTRA_USER_ID, userId)
                                        putExtra(MiuixDdGroupFieldsActivity.EXTRA_SECTION, section.code)
                                    }
                                )
                            }
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))

                // 群管理：按群设置启用、盲贴、应贴能量、浇水与批量退群
                SmallTitle(text = "群管理")
                CardColumn {
                    ArrowPreference(
                        title = "钉钉群",
                        summary = "按群设置启用、盲贴、应贴能量、浇水与批量退群",
                        onClick = {
                            // 群页会重新 DdConfigV2.load(userId) 覆盖单例，先把本页改动落盘
                            activity.persistSilent()
                            activity.startActivity(
                                Intent(activity, MiuixDdGroupsActivity::class.java).apply {
                                    putExtra(MiuixDdGroupsActivity.EXTRA_USER_ID, userId)
                                }
                            )
                        }
                    )
                }
                Spacer(Modifier.height(16.dp))

                // 钉钉日志：与支付宝日志目录/内容完全不同，因此放在钉钉配置里
                SmallTitle(text = "日志")
                CardColumn {
                    listOf(
                        MiuixDdLogActivity.KIND_RECORD to "贴贴/浇水/失败流水",
                        MiuixDdLogActivity.KIND_WATER to "浇水结果与授权续绑记录",
                        MiuixDdLogActivity.KIND_RUNTIME to "LWP 请求与执行过程",
                        MiuixDdLogActivity.KIND_CAPTURE to "钉钉侧抓包记录"
                    ).forEach { (kind, summary) ->
                        ArrowPreference(
                            title = ddLogTitle(kind),
                            summary = summary,
                            onClick = {
                                activity.startActivity(
                                    Intent(activity, MiuixDdLogActivity::class.java).apply {
                                        putExtra(MiuixDdLogActivity.EXTRA_KIND, kind)
                                    }
                                )
                            }
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            if (showDeleteDialog) {
                ConfirmDialog(
                    title = "警告",
                    text = "确认删除该钉钉配置？删除后将从默认配置重新开始。",
                    onConfirm = {
                        showDeleteDialog = false
                        val deleted = FileUtil.deleteFile(activity.configFile())
                        ToastUtil.show(context, if (deleted) "配置删除成功" else "删除失败，请检查存储权限")
                        activity.finish()
                    },
                    onDismiss = { showDeleteDialog = false }
                )
            }
        }
    }
}

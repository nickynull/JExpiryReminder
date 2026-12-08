package com.jimmy.expiryreminder

import androidx.compose.runtime.saveable.mapSaver

/** 离开二级页的转场方式：返回走横向滑出，跟手拖拽提交走瞬时互换，保存/删除走淡入淡出。 */
internal enum class ExitKind { Enter, ByButton, ByDrag, AfterSave }

sealed interface Screen {
    data object Home : Screen

    /** [defaultCategory] / [defaultSpace] / [defaultRepeatEnabled] 只在新增（[itemId] 为 null）时生效，来自主页当前的筛选。 */
    data class Edit(
        val itemId: String?,
        val defaultCategory: String? = null,
        /** 主页筛选的空间；「全部空间」「未分配」时为空，新增物品默认不归属空间。 */
        val defaultSpace: String? = null,
        /** 主页当前处于「周期提醒」列表时为 true，新增物品默认打开周期开关。 */
        val defaultRepeatEnabled: Boolean = false,
        /** 识别预填结果；普通新增/编辑为 null。不持久化，仅页面间传递。 */
        val prefill: com.jimmy.expiryreminder.ocr.PrefillDraft? = null,
    ) : Screen
    data object Settings : Screen

    /** 分类管理（独立页面，不再是弹窗）。 */
    data object Categories : Screen

    /** 空间管理（独立页面）。 */
    data object Spaces : Screen

    /** 归档页：已归档物品列表，可调回或删除。 */
    data object Archive : Screen

    /** 跨设备传输：从首页多选「分享」进来时带 [itemIds]，从设置进来时为空。 */
    data class Transfer(val itemIds: List<String> = emptyList()) : Screen

    /** 选图页。[initialUris] 用于从识别进度页返回时带回已选照片。 */
    data class PickImages(
        val defaultCategory: String? = null,
        val defaultSpace: String? = null,
        val initialUris: List<String> = emptyList(),
    ) : Screen

    /** 识别进度页。uri 存字符串，便于 rememberSaveable 序列化。 */
    data class OcrProgress(
        val defaultCategory: String? = null,
        val defaultSpace: String? = null,
        val uris: List<String> = emptyList(),
    ) : Screen
}

/**
 * Screen 不是 Bundle 可保存类型（自定义 sealed 类），直接 rememberSaveable 会在
 * 首帧组合时抛 IllegalArgumentException 导致启动即闪退，这里换成手动序列化。
 */
internal val ScreenSaver = mapSaver(
    save = { screen ->
        when (screen) {
            is Screen.Edit -> mapOf(
                "name" to "edit",
                "itemId" to (screen.itemId ?: ""),
                "category" to (screen.defaultCategory ?: ""),
                "space" to (screen.defaultSpace ?: ""),
                "repeat" to screen.defaultRepeatEnabled,
            )
            is Screen.Settings -> mapOf("name" to "settings")
            is Screen.Categories -> mapOf("name" to "categories")
            is Screen.Spaces -> mapOf("name" to "spaces")
            is Screen.Archive -> mapOf("name" to "archive")
            is Screen.Transfer -> mapOf(
                "name" to "transfer",
                "ids" to ArrayList(screen.itemIds),
            )
            is Screen.PickImages -> mapOf(
                "name" to "pick",
                "category" to (screen.defaultCategory ?: ""),
                "space" to (screen.defaultSpace ?: ""),
                "uris" to ArrayList(screen.initialUris),
            )
            is Screen.OcrProgress -> mapOf(
                "name" to "ocr",
                "category" to (screen.defaultCategory ?: ""),
                "space" to (screen.defaultSpace ?: ""),
                "uris" to ArrayList(screen.uris),
            )
            else -> mapOf("name" to "home")
        }
    },
    restore = { map ->
        when (map["name"]) {
            "settings" -> Screen.Settings
            "categories" -> Screen.Categories
            "spaces" -> Screen.Spaces
            "archive" -> Screen.Archive
            "transfer" -> Screen.Transfer(
                (map["ids"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
            )
            "edit" -> Screen.Edit(
                itemId = (map["itemId"] as? String)?.takeIf { it.isNotEmpty() },
                defaultCategory = (map["category"] as? String)?.takeIf { it.isNotEmpty() },
                defaultSpace = (map["space"] as? String)?.takeIf { it.isNotEmpty() },
                defaultRepeatEnabled = map["repeat"] as? Boolean ?: false,
            )
            "pick" -> Screen.PickImages(
                defaultCategory = (map["category"] as? String)?.takeIf { it.isNotEmpty() },
                defaultSpace = (map["space"] as? String)?.takeIf { it.isNotEmpty() },
                initialUris = (map["uris"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
            )
            "ocr" -> Screen.OcrProgress(
                defaultCategory = (map["category"] as? String)?.takeIf { it.isNotEmpty() },
                defaultSpace = (map["space"] as? String)?.takeIf { it.isNotEmpty() },
                uris = (map["uris"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
            )
            else -> Screen.Home
        }
    },
)

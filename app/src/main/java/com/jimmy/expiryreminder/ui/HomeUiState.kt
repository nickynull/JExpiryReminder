package com.jimmy.expiryreminder.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * 主页交互瞬时状态（多选 / 批量弹窗 / 覆盖层）。
 *
 * 生命周期约定（勿回退）：必须用普通 [remember] 创建，跟随 Composable 生灭，
 * 切页即清空。勿改 rememberSaveable（外层 StateHolder 会让它跨页残留）、勿改 ViewModel。
 */
@Stable
internal class HomeUiState {
    var selectMode by mutableStateOf(false)
    var selected by mutableStateOf(setOf<String>())

    // 多选批量操作弹窗
    var batchSpaceDialog by mutableStateOf(false)
    var batchCategoryDialog by mutableStateOf(false)
    var batchArchiveDialog by mutableStateOf(false)
    var batchDeleteDialog by mutableStateOf(false)

    // 按空间分享
    var shareSpaceDialog by mutableStateOf(false)
    var categoryMenuOpen by mutableStateOf(false)
    var spaceMenuOpen by mutableStateOf(false)

    // 全屏图片查看器：图片路径 + 起始下标 + 发起点击的缩略图位置，null = 未打开
    var viewer by mutableStateOf<ViewerState?>(null)

    // 左滑确认：行只上报「停在归档段/删除段」，确认框在页面层弹（行被回收也不会丢）
    var swipeAsk by mutableStateOf<SwipeAsk?>(null)
    // 每次关框自增一次，驱动停在确认位的那一行回弹
    var swipeResetToken by mutableIntStateOf(0)

    /** 关闭左滑确认框，并让停在确认位的那一行回弹。 */
    fun closeSwipeAsk() {
        swipeAsk = null
        swipeResetToken++
    }

    /** 退出多选：清空选择集与多选态，两件事必须同时做。 */
    fun exitSelectMode() {
        selectMode = false
        selected = emptySet()
    }
}

/** 唯一创建入口：普通 remember 作用域，切页即清空。 */
@Composable
internal fun rememberHomeUiState(): HomeUiState = remember { HomeUiState() }

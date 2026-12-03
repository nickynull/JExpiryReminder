package com.jimmy.expiryreminder.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke

/**
 * 相机图标。
 *
 * 项目只依赖 `material-icons-core`，里面没有 PhotoCamera；补 `material-icons-extended`
 * 会往 APK 里塞十几 MB（release 未开混淆，不会被裁掉）。这里直接画一个。
 *
 * @param holeColor 图标「挖空」部分用容器底色填，保证在不同底色上都像镂空。
 */
@Composable
fun CameraGlyph(
    color: Color,
    holeColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val s = size.minDimension
        // 机身
        drawRoundRect(
            color = color,
            topLeft = Offset(s * 0.04f, s * 0.30f),
            size = Size(s * 0.92f, s * 0.56f),
            cornerRadius = CornerRadius(s * 0.16f),
        )
        // 顶部取景器凸起（宽 0.30s，居中于机身中线 0.5s）
        drawRoundRect(
            color = color,
            topLeft = Offset(s * 0.35f, s * 0.15f),
            size = Size(s * 0.30f, s * 0.18f),
            cornerRadius = CornerRadius(s * 0.06f),
        )
        // 镜头：先用底色挖空，再描一圈环
        drawCircle(
            color = holeColor,
            radius = s * 0.17f,
            center = Offset(s * 0.5f, s * 0.58f),
        )
        drawCircle(
            color = color,
            radius = s * 0.115f,
            center = Offset(s * 0.5f, s * 0.58f),
            style = Stroke(width = s * 0.05f),
        )
    }
}

/**
 * 归档图标（抽屉式纸箱）。
 *
 * `material-icons-core` 没有 Archive，补 `material-icons-extended` 会显著增大 APK，
 * 因此与 [CameraGlyph] 一样直接画：上盖 + 中间提手 + 箱体 + 箱面竖槽。
 *
 * @param holeColor 提手与竖槽的挖空色，传容器底色。
 */
@Composable
fun ArchiveGlyph(
    color: Color,
    holeColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val s = size.minDimension
        // 上盖
        drawRoundRect(
            color = color,
            topLeft = Offset(s * 0.08f, s * 0.12f),
            size = Size(s * 0.84f, s * 0.20f),
            cornerRadius = CornerRadius(s * 0.06f),
        )
        // 提手（挖空）
        drawRoundRect(
            color = holeColor,
            topLeft = Offset(s * 0.38f, s * 0.20f),
            size = Size(s * 0.24f, s * 0.07f),
            cornerRadius = CornerRadius(s * 0.02f),
        )
        // 箱体
        drawRoundRect(
            color = color,
            topLeft = Offset(s * 0.13f, s * 0.36f),
            size = Size(s * 0.74f, s * 0.52f),
            cornerRadius = CornerRadius(s * 0.08f),
        )
        // 箱面竖槽（挖空）
        drawRoundRect(
            color = holeColor,
            topLeft = Offset(s * 0.475f, s * 0.47f),
            size = Size(s * 0.05f, s * 0.30f),
            cornerRadius = CornerRadius(s * 0.025f),
        )
    }
}

/**
 * 保存/下载图标（向下的箭头落到横线上）。
 *
 * `material-icons-core` 没有 Download，与 [CameraGlyph]/[ArchiveGlyph] 一样直接画，
 * 不引 `material-icons-extended`（会显著增大 APK）。纯单色，无挖空：
 * 箭头杆 + 箭头两翼 + 底部托盘。
 */
@Composable
fun DownloadGlyph(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val s = size.minDimension
        val stroke = s * 0.085f
        // 竖杆
        drawLine(
            color = color,
            start = Offset(s * 0.5f, s * 0.16f),
            end = Offset(s * 0.5f, s * 0.62f),
            strokeWidth = stroke,
        )
        // 箭头两翼
        drawLine(
            color = color,
            start = Offset(s * 0.28f, s * 0.42f),
            end = Offset(s * 0.5f, s * 0.64f),
            strokeWidth = stroke,
        )
        drawLine(
            color = color,
            start = Offset(s * 0.72f, s * 0.42f),
            end = Offset(s * 0.5f, s * 0.64f),
            strokeWidth = stroke,
        )
        // 底部托盘
        drawLine(
            color = color,
            start = Offset(s * 0.18f, s * 0.80f),
            end = Offset(s * 0.82f, s * 0.80f),
            strokeWidth = stroke,
        )
    }
}

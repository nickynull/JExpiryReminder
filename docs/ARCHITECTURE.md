# JExpiryReminder 架构与踩坑约定

> 本文记录项目中**有意如此、勿回退**的设计决策与踩坑定案。
> 这些约定大多是踩过坑后定下的，回退会引入已经修复过的问题。修改相关代码前请先读对应条目。
> 最后更新：2026-12-04（P0/P1 结构重构后）。

---

## 1. 协作与交付约定（最高优先级）

- **禁止自行启动模拟器**：本环境 AEHD 起不来。验证一律交用户真机；崩溃日志用 `adb logcat -b crash` 抓取。
- **交付流程**：`./gradlew :app:assembleDebug` → 复制到桌面 `JExpiryReminder-<versionName>-debug.apk` → 文本告知路径。清理旧包前先列清单确认并走回收站。**APK 不预览**，只给路径。
- **多任务并行时不出包**：避免多个改动叠加后无法定位问题。
- **手势/组件只用官方公开 API**：禁止自造 `pointerInput` 位移测量、禁止用弃用 API 绕路。
- **环境**：debug 包名带 `.debug`、应用名「到期提醒D」；JDK `~/.jdks/microsoft-jdk-17`；SDK android-36；SDK 走腾讯镜像，Gradle/Maven 走项目镜像。

---

## 2. 代码结构（2026-12-04 P0/P1 重构定案，勿回退）

### 2.1 巨型文件已拆分

| 原文件 | 原行数 → 现行数 |
|---|---|
| `HomeScreen.kt` | 2588 → 1952 |
| `EditScreen.kt` | 2480 → 1922 |
| `MainActivity.kt` | 638 → 530 |
| `ExpiryStore.kt` | 994 → 155 |

新增同包文件：`ui/HomeDialogs.kt`、`ui/EditDialogs.kt`、`ui/HomeChrome.kt`、`AppNav.kt`、`ui/Images.kt`、`ui/CommonInputs.kt`、`ui/DesignTokens.kt`、`ui/Feedback.kt`；`core/` 下新增 `ExpiryQueries.kt`、`ExpiryItemOps.kt`、`ExpiryCategoryOps.kt`、`ExpirySpaceOps.kt`、`ExpirySync.kt`。

### 2.2 ExpiryStore = 单一聚合根

- `_state` / `mutex` / `lastHashes` / `contentHash` / `persistLocked` 是 **internal** 成员（勿改回 private），供同包扩展函数访问。
- 40+ 个方法按领域拆成同包扩展函数 `fun ExpiryStore.xxx()`。
- **调用方用 `store.xxx()` 不变，但必须 `import com.jimmy.expiryreminder.core.{方法名}`**。新写调用别忘补 import；`store::method` 形式的方法引用同样需要。
- `mergeValue` 必须留在 companion object（测试以 `ExpiryStore.mergeValue(...)` 静态调用）。
- `State` 是 `ExpiryStore` 的嵌套类，扩展函数里要写 `ExpiryStore.State()`。
- 拆分采用扩展函数而非独立类：所有写方法共享 `_state` + `mutex` + `persistLocked`，改成独立类会暴露内部状态或引入大量转发样板。

### 2.3 状态层维持现状（不引 ViewModel）

- `filter` 由导航层持有，是跨页契约，勿下沉。
- 主页瞬时状态（`selectMode` / `selected` / 对话框 flag / `viewer` / `swipeAsk`）用普通 `remember`，**切页即清空**。
- 编辑页表单用 `remember` + `key(itemId)`，**每次进入都干净、不恢复草稿**。
- **不引入 ViewModel**：Activity 作用域的 ViewModel 会让上述两类状态跨页残留，破坏既定行为；其收益已被 `rememberSaveableStateHolder` + Store 单例覆盖。除非将来引入 Navigation Compose 再按新架构重来。

### 2.4 不拆的两处（强耦合，勿强行抽 composable）

- **首页顶部 JSX 块**：遮罩 + 头部 + 统计卡 + 分类行，强耦合 `topBarHeightPx` / `catRowTopPx` 测量回调、`frostAlpha` 闭包和 30+ 状态，硬拆会参数爆炸并引入行为偏差。
- **导航逻辑本体**：`setContent` 内深度耦合 Activity 字段（`pendingNav` / `pendingLocate` / `notifPermission`）与 `rememberSaveableStateHolder`，只把 `Screen` / `ScreenSaver` / `ExitKind` 纯定义抽到了 `AppNav.kt`。

### 2.5 测试

- 全项目 136 个单测（P0 前 10 个）：`StoreMergeTest` 10 个、`ReminderMissedTest` 8 个、`SpacesTest` 补 3 个。

---

## 3. 全站提示 AppToast（2026-12-03 定案）

- 唯一入口 `ui/AppToast.kt`：`toast.show(msg, isError)`。覆盖式不排队；M3 Snackbar `withDismissAction` 自带 ×；顶部居中 + horizontal16 / top8dp。
- 管理页重名/空名的 inline 红字不属于 toast，勿改为 toast。
- **底色**：正常 = 品牌琥珀 `#E6A23C` 底白字，错误 = 深红 `#B3261E` 底白字（文件内私有常量）。
- **承载在 WindowManager raw 子窗口**，勿回退 Compose Dialog 或 `android.app.Dialog`：
  - Compose Dialog 的 `DialogProperties` 无 dim 参数，`setGravity` 被内部布局覆盖；
  - `android.app.Dialog` 即使 `Theme_Translucent` 也会把状态栏染黑边，窗口定位纠缠不清。
  - 终案：`WindowManager.addView`，`TYPE_APPLICATION_PANEL`（token = activity window token）+ `PixelFormat.TRANSLUCENT` + `FLAG_NOT_FOCUSABLE | NOT_TOUCH_MODAL | LAYOUT_IN_SCREEN`；gravity TOP + `y = statusBars insets top + 8dp`（`ViewCompat.getRootWindowInsets` 取）；每次 show 先 `removeView` 再 `addView` 压 Z 序（盖在 AlertDialog/查看器上）。
- **关键坑**：Kotlin 2.4 解析不到 KMP androidMain 类 `ViewTreeLifecycleOwner` / `ViewModelStoreOwner` / `SavedStateRegistryOwner`（加 `-android` 依赖也不行）→ 用 Java helper `ui/ToastViewOwnerHelper.java` 注入三个 owner（activity 本身即三者实现）。MainActivity 只做 `CompositionLocalProvider` 提供状态，无 `AppToastHost` 挂载。

---

## 4. 业务口径

- **空间**：空串 `spaceId` = 「未分配」唯一默认态；未分配不显示空间信息；脏 `spaceId` 在查询侧归一、只在编辑保存时自然归一。
- **循环周期**：到期日 = 上次完成日 + 周期，**不减一天**（`computeCycleExpireAt`）；普通倒数提醒物品含首尾仍 −1，两套口径不合并；EditScreen 三处按 `repeatEnabled` 分流。
- **提醒**：Manifest 用 `USE_EXACT_ALARM`（上架才改回）；精确可用且 `useAlarmClock` 走 `setAlarmClock`；触发后延迟 3 分钟 `scheduleRefill` 整包重排；前台兜底只补发「当天推送时刻已过」，`notifiedKeys`（`日期:itemId:天数`）去重。
- **流体云默认关**：`liveUpdateEnabled=false`，settings 7→8 迁移强制关；常驻通知 `LIVE_SUMMARY_ID=9100`。
- **跨设备**：targetSdk 36 本地网络由 `INTERNET` 隐式授予，勿声明 `ACCESS_LOCAL_NETWORK` / `NEARBY_WIFI_DEVICES`；发现层失败必须暴露给 UI；IPv4 优先。

---

## 5. 视觉与交互（公共组件同包 `ui`，符号名唯一入口）

- **无毛玻璃**：Haze 已移除，现状 = 无依赖模拟磨砂 `frostedPanel` + 顶/底渐隐；settings 版本保持 5。
- **按钮全站白色磨砂**（11-30 终案）：`frostedPanel` / `frostedButton` / `frostedPill` 均白底；`BrandButtonFill` / `OnBrandButton` 已删，勿再引入。
  - 导航/选择类 + 非按钮面板 → `frostedPanel`；
  - 操作按钮（保存/确定/拍照/新增/识别）→ `frostedButton` / `frostedPill`，文字 primary（选图「从相册选择」= onSurface）。
  - RemindPicker 琥珀选中态、归档滑色/组件品牌黄是独立约定，勿一并改。
- **磨砂阴影只改 `DesignTokens.kt`**：`frostedPanel` 16dp、`frostedPill` 20dp、圆钮默认 16dp。
- **Common.kt 已于 2026-12-03 删除拆分**：
  - `frostedPanel` / `AppSwitch` / `contentCard` / `frostedButton` / `frostedPill` / `PageTitleStyle` / `SectionHeader` / `FrostedCircleButton` → `DesignTokens.kt`；
  - `InputBox`×2 / `InputBoxShell` / `ClearFieldButton` / `PillInput` → `CommonInputs.kt`；
  - `DataImage` / `DraftImage` / `rememberFileForPath` → `Images.kt`；
  - `rememberSegmentTick` + `TickMillis` / `TickAmplitude` → `Feedback.kt`。
  - 符号名、行为、调用方零改动，勿回退合并回 `Common.kt`。
- 内容卡 18dp（管理页行 14dp 例外）；胶囊必须 `.height(46.dp)`，**禁 `heightIn`**（会撑满整屏，ListModeSwitcher 内层无 `fillMaxSize` 例外）；底部栏统一 `navigationBarsPadding` + h16 / v12；主按钮 46dp 圆角 23dp。
- 按钮圆角 `shapes.small`（12dp）；设置页动作走右侧按钮 +「?」帮助（`HelpTitle`，文案在 `ui/SettingsHelp.kt`）；**不引 icons-extended**，缺图标手绘（`Glyphs.kt`）。
- 二级页返回键 = 裸 `IconButton` + 24dp ArrowBack；`TopAppBar containerColor=Transparent`（标题块底色 = 页面底色）。
- 物品卡色条内缩引用 `cardRadius`，勿写死数字。

---

## 6. 主页结构

- 切分类：`LazyColumn` 包 `key(filter.category)`，行 `animateItem(fadeOutSpec=null)`。
- 统计卡顺序 = `StatCard` 枚举声明序；**不加 60 天内卡**（回滚过两次）。
- 滑切触感 `rememberSegmentTick()`：API 34+ 系统 SegmentTick，以下 Vibrator 12ms 振幅 70。
- 手势：整页右滑切倒数提醒/周期提醒；切分类只在搜索胶囊横滑（40dp 一格可绕回）。
- 「完成本次」恒右列最后一项；右列已包 `LocalMinimumInteractiveComponentSize provides 0.dp`（M3 Surface 强制 48dp 触摸盒虚增高度）**勿删**；天数 Text `lineHeight=16.sp` + `Trim.Both`，两处 Spacer 4dp。
- 顶部归档入口：设置钮左侧 46dp 磨砂圆钮 + `ArchiveGlyph`。

---

## 7. 列表行左滑（HomeScreen ItemRow）

- `AnchoredDraggableState` + `RowSwipeStage{Settled,First,Delete}`；锚点 0.28 / 0.58 / 0.43（`DeleteSwitch` 由中点推导，勿手写）。
- 主页首段「归档」黄 `#E6A23C`、归档页「调回」绿 = `ExpiryStatus.normal.color`（勿用 primary）。
- 未自定义 `flingBehavior`；`SwipeToDismissBox` 已弃用；红底内缩 2dp 防渗色。

---

## 8. 归档页 / 管理页

- `ArchiveScreen` 独立 composable，勿回退成 HomeScreen 复用；归档调回只走侧滑、无行内按钮。
- `SelectionBar` 在 `HomeScreen.kt` internal 共用；跨页共享只有 `ItemRow` / `CountBadge` / `SwipeAsk` / `ViewerState`。
- 管理页（SortRow 56dp / 卡 14dp）：点行改名、色点换色、× 删除、重名/空名 inline 红字（勿用 Toast）；空间顺序 = `state.spaces` 列表序；「全部分类」= `Categories.ALL` 钉顶部。

---

## 9. 返回与图片查看器

- Manifest 显式 `enableOnBackInvokedCallback="false"`，勿删；返回自绘（`AnimatedContent` / `BackDragStrip` / 查看器缩回）。
- 查看器 = v2.0.0 Dialog 宿主那套（`decorFitsSystemWindows=false` + `setWindowAnimations(0)` + `setDimAmount(0f)`），勿用 v2.1.0 Popup 版；盒子从缩略图 rect 插值、恒 Crop、`CloseSpec=320ms CubicBezier(.25,.8,.25,1)`。

---

## 10. 小组件

- **字号一律 dp 禁 sp**；卡片圆角 20dp（改须同步 `widget_bg` + `preview_bg` + `gen_widget_preview.py` 并重生成 PNG）；列表行紧凑式 minHeight 26dp、名 13dp / 天数 12dp；不放到期日期与模式标注。
- 头部统一：「N 提醒」16dp 加粗 +「提醒」10dp 主色；圆钮 24dp 白字 `#FFC107` 底。
- `isCompact`（w<250dp 或 h<100dp）：无统计数 / 行内无天数；缺视图 Provider 必须按 compact 分流赋值（对不存在 id 赋值抛异常）；Factory 每次 `onDataSetChanged` 重读 Options。
- 预览：ColorOS 只认 `previewImage` 静态 PNG（Pillow 3px/dp，脚本在 `tools/`）。
- 行点击 = 回主页定位（滚动 + 高亮 1.6s）：`LaunchedEffect` 只以 `locateItemId` 为 key，四步等待（数据轮询 → 复位筛选 → 现算平铺下标 → 轮询 `totalItemsCount` 再滚动）勿回退。
- 日历 42 格按实际周数 GONE 多余行；「天/日」切换钮：日历 22dp / 列表 24dp 置相机左侧，复用 `WidgetPrefs(cal_show_date)` 全局开关，广播 `WIDGET_TOGGLE_DATE_MODE` → `refreshAll`；两模式右侧文字统一 10dp；紧凑卡不加按钮。
- **切模式后按钮文字必须刷**（2026-12-03 定案）：ColorOS 上从广播路径 `updateAppWidget` 刷静态视图（按钮字样/计数）不可靠，只有 Factory 重绑这条路径实测可用。日历/列表都靠 `Factory.onDataSetChanged` 在签名（模式+主题）变化时直推整卡：`Calendar.pushViews` / `ExpiryWidgetBase.pushViews`（后者按 appWidgetId 的 provider className 反查 Small/Medium/Large new 实例调 `buildViews`，用 `getAppWidgetInfo(id)?.provider?.className`，无 getComponentName API）。Provider 的整卡构建已提取为 `buildViews`，`updateOne` 只做 `updateAppWidget` + `notify`。列表组件曾漏此直推导致切模式后按钮文字不更新（行文字因 notify 重绑会刷）。
- 深浅色：`isDark` system 档读 `Resources.getSystem().configuration`；深色底 `#292929`；`App.onCreate` 注册 `ACTION_CONFIGURATION_CHANGED` 重刷；SettingsScreen 切主题两处都要 `refreshAll`。

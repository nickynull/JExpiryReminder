# Changelog

## [2.10.2](https://github.com/nickynull/JExpiryReminder/compare/v2.10.1...v2.10.2) (2027-01-02)


### Bug Fixes

* **edit:** 到期日期控件移除日历图标，与生产日期一致 ([f8c2edd](https://github.com/nickynull/JExpiryReminder/commit/f8c2eddc83219155421982b3cb33d24af6addd7e))
* **widget:** 日历日期格与角标采用确定性几何尺寸 ([949e0f1](https://github.com/nickynull/JExpiryReminder/commit/949e0f1e94f8f188a60c1a879fb5d157b721e580))

## [2.10.1](https://github.com/nickynull/JExpiryReminder/compare/v2.10.0...v2.10.1) (2027-01-01)


### Bug Fixes

* **widget:** 日历角标自适应高度与上限，字号/跨天刷新立即生效 ([8605024](https://github.com/nickynull/JExpiryReminder/commit/8605024a79325cee54d0014daa5965ba2fa4c7fa))

## [2.10.0](https://github.com/nickynull/JExpiryReminder/compare/v2.9.0...v2.10.0) (2026-12-19)


### Features

* **widget:** 桌面组件字体独立倍率调节，修复图片查看器缩放锚点 ([2724f5b](https://github.com/nickynull/JExpiryReminder/commit/2724f5b0409d2e0c275afcb61a5962daafdbb517))

## [2.9.0](https://github.com/nickynull/JExpiryReminder/compare/v2.8.2...v2.9.0) (2026-12-12)


### Features

* **edit:** 从相册选择图片改回多选模式 ([032e3e5](https://github.com/nickynull/JExpiryReminder/commit/032e3e563e338ddc32c77cbe1d241d7b4e35db63))

## [2.8.2](https://github.com/nickynull/JExpiryReminder/compare/v2.8.1...v2.8.2) (2026-12-10)


### Bug Fixes

* **widget:** 加固跨天刷新闹钟链，统一周期提醒命名并补齐新增默认值 ([dfc6465](https://github.com/nickynull/JExpiryReminder/commit/dfc6465569925513a5c158460e127906a919c58d))

## [2.8.1](https://github.com/nickynull/JExpiryReminder/compare/v2.8.0...v2.8.1) (2026-12-06)


### Bug Fixes

* **widget:** 跨天时组件日期不刷新，增加链式零点闹钟 ([8717ae4](https://github.com/nickynull/JExpiryReminder/commit/8717ae4727c28ead833a730880f72929448022ba))

## [2.8.0](https://github.com/nickynull/JExpiryReminder/compare/v2.7.0...v2.8.0) (2026-12-04)


### Features

* **home:** 双击标题回顶——复用 scrollTopPending 指令串行消化 ([652583f](https://github.com/nickynull/JExpiryReminder/commit/652583fb6678dd9854c0e8e8fca8255484b87496))
* 全站顶部提示、相册保存与表单校验完善 ([0b48fd5](https://github.com/nickynull/JExpiryReminder/commit/0b48fd5a5fee65cda88f0070401d724c4977ac23))


### Bug Fixes

* **home:** 重构列表为槽位单源并收敛唯一滚动执行器，修复组件定位高亮失效 ([5e85202](https://github.com/nickynull/JExpiryReminder/commit/5e8520244f0102b9b0544a52711dc9c710e36513))
* **home:** 阻断顶部实色遮罩区的穿透点击 ([f203f56](https://github.com/nickynull/JExpiryReminder/commit/f203f5662594fd2cf39083d014c9e8067f9fb555))

## [2.7.0](https://github.com/nickynull/JExpiryReminder/compare/v2.6.1...v2.7.0) (2026-11-30)


### Features

* **ui:** 新增字体大小设置，应用文字不再跟随系统缩放 ([1da1338](https://github.com/nickynull/JExpiryReminder/commit/1da13383fdf85b301582eaa1a834df7599ee1328))
* **widget:** 日历组件新增倒计时/日期显示切换钮 ([2b723ac](https://github.com/nickynull/JExpiryReminder/commit/2b723ac5b2a14ceb491453ea30068acc266c0be5))
* **widget:** 日历角标改为圆角方块并 1:1 重绘预览图 ([1c6e8cd](https://github.com/nickynull/JExpiryReminder/commit/1c6e8cd57b37485107dface01c3a635f6af404de))

## [2.6.1](https://github.com/nickynull/JExpiryReminder/compare/v2.6.0...v2.6.1) (2026-11-29)


### Bug Fixes

* **test:** 深色卡片底色断言同步为 [#292929](https://github.com/nickynull/JExpiryReminder/issues/292929)（对齐 2026-11-29 视觉定案） ([d7fab05](https://github.com/nickynull/JExpiryReminder/commit/d7fab05cb10274e47a5159303dcb0ea9cd3af8e2))

## [2.6.0](https://github.com/nickynull/JExpiryReminder/compare/v2.5.0...v2.6.0) (2026-11-29)


### Features

* **widget:** 新增 4×2 日历小组件（含农历/节气/节日）并适配深色模式 ([2c555b2](https://github.com/nickynull/JExpiryReminder/commit/2c555b22554058677222a2b158c27aea1b449ea4))

## [2.5.0](https://github.com/nickynull/JExpiryReminder/compare/v2.4.0...v2.5.0) (2026-11-29)


### Features

* **search:** 键盘收起时按搜索词分流，有字保留搜索模式并摘焦点 ([0f34b8c](https://github.com/nickynull/JExpiryReminder/commit/0f34b8c7b911d337a4ab214ffce3856ebd8978ff))

## [2.4.0](https://github.com/nickynull/JExpiryReminder/compare/v2.3.0...v2.4.0) (2026-11-27)


### Features

* 小组件视觉重做与紧凑布局、选择器预览图 ([b761276](https://github.com/nickynull/JExpiryReminder/commit/b761276dd57289fa2858110e470c34a95f463cdd))

## [2.3.0](https://github.com/nickynull/JExpiryReminder/compare/v2.2.0...v2.3.0) (2026-11-25)


### Features

* 全站 UI 风格统一（标题底色、内容卡、按钮、分组标题） ([0d60c59](https://github.com/nickynull/JExpiryReminder/commit/0d60c59fb2913d84ee9ae0edcff4e585d2f25bb5))

## [2.2.0](https://github.com/nickynull/JExpiryReminder/compare/v2.1.0...v2.2.0) (2026-11-24)


### Features

* 统一管理页排序组件、两段式左滑、循环任务与流体云行为调整 ([de1cb46](https://github.com/nickynull/JExpiryReminder/commit/de1cb46e6213232461b67ffe31133defc9314553))

## [2.1.0](https://github.com/nickynull/JExpiryReminder/compare/v2.0.0...v2.1.0) (2026-11-23)


### Features

* **remind:** 循环任务支持定点提醒时刻，周期 1 天可正常推进 ([68419ff](https://github.com/nickynull/JExpiryReminder/commit/68419fff8315f5ce37569890ef415c4ae235fe7c))
* 整合本地分支功能（不含局域网自动同步） ([1de5c47](https://github.com/nickynull/JExpiryReminder/commit/1de5c4772ddca8330f05be73187f0ab3426763b8))
* 整合本地功能：定点提醒、归档、小组件混排、OCR 裁剪识别与返回手势 ([a4edd96](https://github.com/nickynull/JExpiryReminder/commit/a4edd967fe101da86485cecfca307e8a04cb233a))

## [2.0.0](https://github.com/nickynull/JExpiryReminder/compare/v1.14.0...v2.0.0) (2026-11-16)


### ⚠ BREAKING CHANGES

* 完全移除局域网自动同步功能

### Features

* 完全移除局域网自动同步功能 ([21ac692](https://github.com/nickynull/JExpiryReminder/commit/21ac6920e5db8897f17f19e7d3a81fb776bd084f))

## [1.14.0](https://github.com/nickynull/JExpiryReminder/compare/v1.13.0...v1.14.0) (2026-11-16)


### Features

* **ui:** 主页/设置视觉与交互重构，修复多处 UI 问题 ([c0513e8](https://github.com/nickynull/JExpiryReminder/commit/c0513e804f7217d6e0ffabc069900394fb10e3b1))

## [1.13.0](https://github.com/nickynull/JExpiryReminder/compare/v1.12.0...v1.13.0) (2026-11-16)


### Features

* **app:** 长按桌面图标提供「新增物品 / 拍照识别」快捷方式 ([b3b889c](https://github.com/nickynull/JExpiryReminder/commit/b3b889c8a0f1bf10c70be3727323b0747e68264e))
* **app:** 长按桌面图标提供「新增物品 / 拍照识别」快捷方式 ([38c06f8](https://github.com/nickynull/JExpiryReminder/commit/38c06f8aa1a496bc19faf09a133ac4620ac9706a))
* **sync:** 同一 Wi-Fi 下自动发现设备并增量合并数据 ([abf4f25](https://github.com/nickynull/JExpiryReminder/commit/abf4f255abab5db4d56e59be266b41d36ca5b27b))
* **sync:** 同一 Wi-Fi 下自动发现设备并增量合并数据 ([67accec](https://github.com/nickynull/JExpiryReminder/commit/67accec92466b6eaf5b9fa9f547588e80f092489))
* **ui:** 首页视觉外壳重做，图片查看器支持手势缩放 ([acb4959](https://github.com/nickynull/JExpiryReminder/commit/acb49596948cd13a509906d94d76eef441bc2f4a))
* **ui:** 首页视觉外壳重做，图片查看器支持手势缩放 ([bb29f29](https://github.com/nickynull/JExpiryReminder/commit/bb29f292224bf5c1d418cc2d6ab4dd8b3b7b4bd3))
* **widget:** 桌面小组件，三种尺寸展示到期清单 ([3a713ad](https://github.com/nickynull/JExpiryReminder/commit/3a713ad5756ab86a134b5c3c9b0e6e3791f30c46))
* **widget:** 桌面小组件，三种尺寸展示到期清单 ([62a37b4](https://github.com/nickynull/JExpiryReminder/commit/62a37b45ac92d6af6c0c2f0d609ebb4963fcc87c))

## [1.12.0](https://github.com/nickynull/JExpiryReminder/compare/v1.11.0...v1.12.0) (2026-11-16)


### Features

* **提醒:** 分类可配置新增时的默认提前提醒天数 ([c1cb1c3](https://github.com/nickynull/JExpiryReminder/commit/c1cb1c344d21194c2c060ad01168bccfa648cbf5))
* **空间:** 删除空间不再要求空间为空，物品自动转为「未分配」 ([e90e3f3](https://github.com/nickynull/JExpiryReminder/commit/e90e3f323296089f203b444f8d2f53f4420e48b0))
* **编辑:** 新增物品时提示同名/相似物品，可直接跳去编辑已有条目 ([50daed6](https://github.com/nickynull/JExpiryReminder/commit/50daed6c828d67a2779dcd74786e067ac800cbb6))

## [1.11.0](https://github.com/nickynull/JExpiryReminder/compare/v1.10.0...v1.11.0) (2026-11-15)


### Features

* 新增物品时自动带入主页当前筛选的空间 ([95acfe5](https://github.com/nickynull/JExpiryReminder/commit/95acfe51fb635ba0d455c626caadfea0af7ef150))

## [1.10.0](https://github.com/nickynull/JExpiryReminder/compare/v1.9.2...v1.10.0) (2026-11-15)


### Features

* 主页卡片图文重新排版——数量贴名称、缩略图与张数并排到右列 ([835adf9](https://github.com/nickynull/JExpiryReminder/commit/835adf943c10ce60295cd5d330cdf0dd58311d9d))

## [1.9.2](https://github.com/nickynull/JExpiryReminder/compare/v1.9.1...v1.9.2) (2026-11-15)


### Bug Fixes

* 跨设备分享搜不到设备时不再静默失败 ([f1f7539](https://github.com/nickynull/JExpiryReminder/commit/f1f75394666fba218ee00cc152fc0a492b43877b))

## [1.9.1](https://github.com/nickynull/JExpiryReminder/compare/v1.9.0...v1.9.1) (2026-11-15)


### Bug Fixes

* 从编辑页返回主页保留列表滚动位置 ([75ef308](https://github.com/nickynull/JExpiryReminder/commit/75ef308cbc8f65a87d34fb603c0fbac4ffd48359))

## [1.9.0](https://github.com/nickynull/JExpiryReminder/compare/v1.8.0...v1.9.0) (2026-11-14)


### Features

* 时刻与日期选择改为滚轮 + 输入框 ([f7e2c8d](https://github.com/nickynull/JExpiryReminder/commit/f7e2c8da6cf617789a31356bba98950435f760a2))
* 编辑页布局对齐优化——空间/分类、到期日期/数量同行各半，移除有效期灰底分组 ([fd4f1c3](https://github.com/nickynull/JExpiryReminder/commit/fd4f1c36e67fbd8a190b8b64b9b0ad48354205ef))

## [1.8.0](https://github.com/nickynull/JExpiryReminder/compare/v1.7.0...v1.8.0) (2026-11-14)


### Features

* 主页统计卡支持自定义显示 ([f2feca5](https://github.com/nickynull/JExpiryReminder/commit/f2feca556c43c8ad87c5191989b010076eb061a9))


### Bug Fixes

* 修复退出应用后提醒通知不弹 ([67bf5b3](https://github.com/nickynull/JExpiryReminder/commit/67bf5b3e06b8175fb4e78c41c4a9ad3994b102b9))

## [1.7.0](https://github.com/nickynull/JExpiryReminder/compare/v1.6.0...v1.7.0) (2026-11-13)


### Features

* 去掉内置默认空间，物品默认无空间归属 ([db1ebb5](https://github.com/nickynull/JExpiryReminder/commit/db1ebb5249cebc738ecfcf478c0b6b58eda90761))

## [1.6.0](https://github.com/nickynull/JExpiryReminder/compare/v1.5.0...v1.6.0) (2026-11-12)


### Features

* 空间归属、跨设备分享与空间同步 ([5346442](https://github.com/nickynull/JExpiryReminder/commit/5346442d789170c19ef54a7265ac80cf28c81bbf))

## [1.5.0](https://github.com/nickynull/JExpiryReminder/compare/v1.4.0...v1.5.0) (2026-11-12)


### Features

* 首页搜索移到底栏、输入框统一、提前提醒天数可自定义 ([1389e70](https://github.com/nickynull/JExpiryReminder/commit/1389e7018cab3f96f0122ecb6169cad29fae891d))

## [1.4.0](https://github.com/nickynull/JExpiryReminder/compare/v1.3.0...v1.4.0) (2026-11-12)


### Features

* 拍照识别录入（离线中文 OCR 预填名称与日期） ([9694129](https://github.com/nickynull/JExpiryReminder/commit/9694129d5e8c9caa520b9cba9eddb682dc235f58))

## [1.3.0](https://github.com/nickynull/JExpiryReminder/compare/v1.2.29...v1.3.0) (2026-11-12)


### Features

* 图片查看器（全屏翻页）+ 列表缩略图 + 图片加载失败占位 ([dd78aa3](https://github.com/nickynull/JExpiryReminder/commit/dd78aa321653b77ce9d76faa11214f0534729eab))

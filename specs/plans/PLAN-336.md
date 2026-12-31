# PLAN-336 分开主底栏的玻璃、导航内容与手势

2026-12-27 · SPEC-336 已确认，用户要求先不构建。工作区 main 1b9ae7d，已有 479 项变更，涉及本次的 FloatingBottomBar、MainScreen、FloatingBottomBarInteractionTest 开始时均无差异。上次 Debug 2.9.6-beta / 338，版本文件已是下次 2.9.7-beta / 339。保留工作区、用户设置与版本文件。本轮不依赖设备。

## 现场证据

截图中主页按压时有两组边缘和文字，阅读列表静止时封面被糊成色块。FloatingBottomBar.kt 的可见 Row 与透明的采样 Row 都调用 content。第二份放大至 1.2 倍，再通过 rememberCombinedBackdrop 和放大指示器绘到第一份上。两处 blur 都取主题参数，默认 8dp。MainScreen.kt 在非主页且切页停稳时启用页面采样。原有页面采样限制、悬浮听书胶囊以及网页按压反馈与本次主底栏分开处理。

## 步骤和验证

1. TC1 / AC1、AC2 在 FloatingBottomBar 区分具有常驻选中项的液态玻璃主底栏与其他路径。清透玻璃只用原背景和折射、高光，移除主底栏额外模糊。先画背景与玻璃指示器，再画唯一一行图标和文字。选中项直接着色，沿用原主题主色和自定义图标策略。MainScreen 仅按需传递已知选中状态，不变更采样时机。保留原填充路径及网页模糊参数。
2. TC2 / AC1、AC3 将玻璃指示器的手势与视觉层分开，复用同一位置、尺寸、偏移和 RTL 计算。手势在前景上方，听书展开时停用。保留原动画输入、点击与重选回调，检查 64dp 条高、56dp 指示高度、收起与还原。沿用原组件和状态，无新设置、文件格式或依赖。
3. TC3 / AC1 至 AC3 在现有测试目录增加回归断言。检查液态玻璃下每项只有一份内容、按住和拖动切换、选中及自定义着色、主底栏和网页栏的模糊差异，保留听书和普通点击覆盖。同步 UI 规范中对应的手机主底栏要求。
4. TC4 / AC4 写入 LOG-336 后仅静态核对源码、条件分支、引用、改动范围和版本文件哈希，执行 git diff --check。暂不执行 Gradle、编译、运行测试、Lint、打包或安装。后续获准构建时在 upstream/Xunye 执行 .\gradlew.bat :app:compileAlohaDebugKotlin :app:testAlohaDebugUnitTest --tests "*FloatingBottomBar*Test" --tests "*MaterialSymbolTest" verifyConfigArchitecture，再执行 :app:lintAlohaDebug 和单独的 :app:assembleAlohaDebug。实机回归页面切换、滚动、拖动和深浅色，单列原有失败。

回退仅撤销本轮底栏及关联测试、UI 文档改动。不涉及数据和配置迁移。

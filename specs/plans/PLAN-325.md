# PLAN-325 对应 SPEC-325
main 1cd1c27，git status -sb 领先 1，保留未提交的 324。LOG-324 双端通过，未接真机，不用模拟器。
1. TC1 复制原 PNG 至 drawable-nodpi，更新页复用朗读着色器并传入专属配色，不支持时渐变，校验图片哈希和渠道。
2. TC2 竖屏跳过通用 slide，横屏复用本地 overlay，手机共用网格内独立 Canvas。以当前普通标签 id、内存快照、可见卡片矩形为输入，短时持有，插值裁剪圆角；结束回原导航，退场期间防重复输入。无图、无痕、无坐标、禁用动画直接回退。磁盘预热异步。检查返回、切换、平板不变。
3. TC3 LOG-198 指向批量创建书卡。精简普通卡动画、层级、封面请求与缓存，列表简介后台处理，随条目取消或复用，不改锁定与排序。检查列表网格和缓存路径。
4. TC4 upstream/Xunye 执行 .\gradlew.bat :app:compileAlohaDebugKotlin :app:compileSystemWvDebugKotlin :app:testAlohaDebugUnitTest --tests "*Bookshelf*" --tests "*BrowserTab*" :app:assembleAlohaDebug --continue --no-configuration-cache；git diff --check、apksigner verify、Get-FileHash。真机动画和 ShelfPerf 无设备记未验证。回退限本轮改动，无数据迁移。

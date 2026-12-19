# PLAN-332
main 1cd1c27，保留尚未打包的 SPEC-330/331。真机 2.9.5-beta 的录屏记录了长按高亮与后续无导航。代码确认停放会话保留旧客户端，菜单回调捕获旧 UI。全页点击失效仍需真机验证。
- TC1 双内核保留客户端，菜单回调用可撤销的绑定，随可见客户端重新注册，释放旧绑定不能清除新绑定；恢复时补装幂等 JS，主框架导航关闭旧菜单。
- TC2 网页钩子只接收有效 HTTP(S) 链接和图片，取消已触发的兜底定时器，提供页面切换与菜单关闭清理；长按以外的点击继续交给内核。原生宿主在已存在选区的短按之后、取消和离开时结束选区。使用包内可用的公开原生选区接口，保留纯文字 ActionMode。
- TC3 新增绑定和 JS 行为用例，静态检查。执行 :app:testAlohaDebugUnitTest --tests '*BrowserContextMenu*' --tests '*BrowserTab*'，再单独执行 :app:assembleAlohaRelease --max-workers=2 --no-configuration-cache --console=plain；核对签名、包名、版本和哈希。真机如未安装记未验证。无持久化迁移，按本轮差异回退。
构建调整：定向测试使用 :app:testAlohaReleaseUnitTest，和 :app:assembleAlohaRelease 合并执行以复用 Release 编译并避免另建 Debug。脚本在 Node 验证原生事件与触摸兜底的去重、取消和普通文本的默认行为。
实际任务图无 testAlohaReleaseUnitTest，执行 testAlohaDebugUnitTest 及 assembleAlohaRelease。测试变体不打包 Debug，也不构建 systemWv。
交付版本调整：两次失败均未产出 APK。确认无 1.7 构建在跑后，恢复本轮初始 Release 版本 1.5/code 14，再执行既定任务与产物校验。
Aloha 1.5 交付后，操作者另行授权构建同版本 systemWv Release。使用 1.5/code 14，仅 assembleSystemWvRelease，完成或失败都还原下一发布版配置 1.6/code 15。核对 APK 签名、变体、versionName、versionCode 和 minSdk。

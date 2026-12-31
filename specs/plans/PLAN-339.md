# PLAN-339 浏览器输入、网页手势与资讯顶栏

2026-12-28 · [SPEC-339](../features/SPEC-339.md) · [LOG-339](../logs/LOG-339.md)

## 基线

main / 1b9ae7d，创建 Spec 前 git status --short 606 项。已有两种宿主、搜索页、主页、会话、资源和 UI 规范等未提交修改，按文件记录哈希后在原基础上增量修改。JDK 21，当前待打版本 2.9.8-beta / 340，本轮不打包。LOG-338 定向测试 89 项通过，全量 1798 项有既存 18 项 API 26 加载最低 API 28 测试包失败，Lint 中断。可比对的 LOG-334 旧 Lint 报告有 191 个错误、533 个警告。无本轮真机授权。

手机主页有 SPEC-175/177 的联想和本机记录逻辑。客户端继承了通用 HTTP 客户端的宽松证书校验，并可能在调用线程读响应体，旧界面没有排除无痕。其他三个输入入口只显示本地匹配。网页有稳定的原生宿主、手动刷新和滚动回调。主页手机固定渐变，平板按 SPEC-203 无渐变。沿用现有工程，不引入新依赖。

## 数据合同与步骤

1. TC1 / AC1、AC2 复用六个 BrowserSearchEngine 和 BrowserSearchSuggest，抽取统一的可取消建议加载。输入必须是聚焦中的主动文字编辑，单独跟踪用户输入和地址回填。去空白、限制长度、拦截网址或疑似敏感地址及无痕。停顿约 200 毫秒后仅向当前引擎的 HTTPS 接口发请求。独立客户端用系统证书校验，禁止重定向和持久化，限制超时与响应大小，后台读取、解码及解析，防止旧结果回写。失败返回空列表，不影响输入、提交和本地候选。最多 8 条去重词。
2. TC2 / AC1、AC2 在 BrowserNtpPrefs 增加默认 true 的布尔偏好，设置页可关闭，变化通知已挂载的搜索框。PhoneNtpSearchOverlay、BrowserNtpScreen、BrowserSessionScreen 和 TabletBrowserChrome / BrowserHomeTabScreen 共用建议状态与引擎。BrowserOmniboxSuggestPanel 支持联想词、去重及可滚动显示。点词走当前引擎构造的搜索 URL，延续原有标签、历史、剪贴板、焦点和搜索记录约定。更新四套设置文案与隐私说明。
3. TC3 / AC3 仅观察真实网页触摸事件，复用 AlohaBrowserCompose 既有容器，两个 flavor 保持相同接口。以当前宿主、加载、滚动与网页模式为准，在已有 BrowserScrollBridge 的滚动反馈上排除内层滚动或禁止过度滚动的页面。单指在顶部起手、竖直向下通过触摸阈值时展示原生进度；按抬手时实际距离判定是否刷新。横向、上滑、多指、长按、取消、切页、全屏视频和非网页状态复位。进度仅驻当前页内存，使用原生顶栏进度区域，复用当前页 reload，不注入网页控件，不改内核实现。
4. TC4 / AC4 以资讯容器相对主页上边缘的实际位置计算渐变强度，按主题和顶栏高度在内容上方、按钮下方绘制，保持手机原有渐变和无资讯平板无渐变。避免内容树缩放、离屏模糊或高频整页重组。
5. TC5 / AC5 同步 docs/UI设计文档.md 和相关说明。增加单元与必要的模拟交互测试，覆盖分流、取消、失败回退、禁用、隐私、手势与渐变边界。完成后记录 Log，执行验证、查证失败及本次变更影响；仅修正本轮问题，补记结果。

## 验证与回退

- git diff --check，核对开工前变更与 app/version.properties。Python 解析四套资源键、占位符和资产，复核新增可见文案和隐私限制。联网可达性只使用公开的普通示例词，不使用用户输入、凭据或历史数据。
- upstream/Xunye 下使用 `.\gradlew.bat --offline --no-configuration-cache --max-workers=2 --console=plain`，追加 `:app:compileAlohaDebugKotlin :app:testAlohaDebugUnitTest --tests "*BrowserSearch*Test" --tests "*BrowserNtp*Test" --tests "*BrowserOmnibox*Test" --tests "*BrowserPull*Test" --tests "*BrowserScroll*Test" --tests "*BrowserTab*Test" --tests "*TabletBrowserLayoutTest" verifyConfigArchitecture --continue`。排障可单独执行其中任务与用例，最终按相同集合复测。另执行 `:app:lintAlohaDebug --continue` 并比较 XML 报告，不下调基线。
- 手机与平板真机待验四处搜索、多引擎切换、断网/关闭/无痕、短拉与长拉、页面内滚动、全屏与长按、资讯滚动与壁纸深浅色。仅默认 Aloha，无 assemble、安装或发布。
- 可按本次差异逐块回退。原设置文件兼容，新开关键在旧版本忽略。不删用户数据、不还原之前未提交的代码。

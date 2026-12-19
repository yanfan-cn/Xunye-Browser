# SPEC-272：无 Aloha 正式线（systemWv）与按需构建规则

> 当前编译规则见 [SPEC-326](SPEC-326.md)。其中默认只验证 Aloha 的规定替代本文原有的例行双版本编译门禁。

| 项目 | 内容 |
| --- | --- |
| Spec ID | SPEC-272 |
| 状态 | Implemented（真机待验） |
| 负责人 | AO |
| 目标阶段 | 发行：无 Aloha 正式线 |
| 需求依据 | 2026-11-26 聊天确认（三项选择）；`docs/产品与开发决策基线.md` §3.5/§5；SPEC-222/244/251 |
| 对应 Plan | [`../plans/PLAN-272.md`](../plans/PLAN-272.md) |
| 关联 | SPEC-108/122/222/244/251 |
| 最后更新 | 2026-11-26 |

## 2. 开工前需求确认

### 已调查事实

- 工程为 `aloha`（默认，捆绑 Aloha Core）与 `systemWv`（系统 WebView，不打包 Aloha AAR）双 flavor；`src/systemWv/java` 提供同名宿主，当前 HEAD 下 `:app:compileSystemWvDebugKotlin` **通过**（2026-11-26，7m24s，BUILD SUCCESSFUL）。
- `minSdk = 28`，原因记录在 `app/build.gradle.kts`：Bergamot 的 Foxlet AAR 清单声明 `minSdkVersion=28`；因此现行 Aloha 包与 systemWv 包都**不能**安装到 Android 8。
- 历史证据：2026-11-06 的 `巡页1.0.0-systemwv.apk` 由当时 `minSdk 26` 的工程产出，可在 Android 8.1 安装；该包早于 SPEC-251，不含 Bergamot。
- 已发布 `巡页1.0.7.apk`（Aloha release，code 8）在 `app/build/outputs/apk/aloha/release/`；`version-release.properties` 已按 SPEC-244 进位至 **1.0.8 / code 9**。
- 本机当前 `adb devices` 无连接设备；无 Android 8 真机。
- 用户可见文案中，`privacyPolicy.md` 写「浏览器内核源自 Aloha Core」，`disclaimer.md` 写「捆绑 Chromium 内核」，`LICENSE.md` 写「发行物中另包含 Chromium」；这些描述在无 Aloha 包中不成立。

### 疑问处理

- 已集中提问：交付范围（只出包 / 取代 Aloha / 两线并存）、是否支持 Android 8、包类型。
- 答复：**两线长期并存**；**不支持 Android 8**（只需结论）；**release 签名包 1.0.7**，并明确「默认只构建 Aloha，未说明就不构建 systemWv」。

### Agent 最终复述

1. 把无 Aloha 版（systemWv）升为与 Aloha 版**并存的正式产品线**：默认产品仍是 Aloha；两线同包名、同签名、同版本号；不承诺功能 100% 齐平，差距按既有清单公开。
2. 本次只出 `巡页1.0.7-systemwv.apk`（release 签名，版本 1.0.7 / code 8，与已发布 Aloha 1.0.7 同号）；不重打 Aloha 包。
3. 以后默认只构建 Aloha；只有操作者明确要求时才构建 systemWv 包；但每次改动都要保证 systemWv 仍能编译。
4. Android 8 不做支持：现行包 `minSdk 28` 装不上，不是「装上了只缺 Bergamot」。
5. 修正用户可见的内核表述，使两种版本都成立；同步 README、交接文档与发布规则。
6. 验证：构建成功、签名证书与 Aloha 1.0.7 一致、包信息与体积核对；本机无设备，装机与真机冒烟如实标未验证。
7. 不做：不推送/不发布；不改 Aloha 包行为；不降 minSdk；不补功能差距。

### 任务下达者确认

- 2026-11-26：「确认，按 1.0.7 出包」。

### 确认后需求变化

- 2026-11-26：操作者追加指令「上传两个 1.0.7 版到 GitHub Release」；据此新增发布动作，其余范围不变。

### 红色问题判定

- 涉及第 1 类「产品定位和范围」：把 systemWv 从旁路实验包升为**并存的正式产品线**，扩大对外承诺范围。
- 判定理由：不改变默认产品内核，不改变技术底座、数据与安全边界；新增的是一条长期维护的正式版本线。
- 上级决策包：操作者在 2026-11-26 聊天中直接选择「Aloha 与无 Aloha 两条正式线长期并存」，并明确默认只构建 Aloha、systemWv 按需构建；该选择即为本次批准。
- 上级批准转述：由当前任务下达者当场作出，无需另行转述。

## 3. 为什么做

Aloha 版只能覆盖 Android 10 及以上，且包体大（1.0.7 约 148 MB）。有一部分用户设备只需系统 WebView 即可浏览与净读，却拿不到一条稳定维护、能长期跟进功能与修复的正式版本。把 systemWv 升为正式并存线后，这部分用户能获得同版本号、同签名的正式安装包，同时默认产品与既有用户不受影响。

## 4. 本次范围

要实现：

- 产出 `巡页1.0.7-systemwv.apk`：release 构建、debug.keystore 签名、数字版本 1.0.7 / `versionCode=8`（应用内显示 `1.0.7-systemwv`），与已发布 Aloha 1.0.7 同号。
- 确立两线并存规则：同包名、同签名、同版本号；默认只构建 Aloha，systemWv 仅在操作者要求时构建；每次代码改动保证两 flavor 均可编译。
- 无 Aloha 包内**不含** Aloha/Bromium 原生库；APK 文件名带 `-systemwv` 后缀；应用内版本名为 `1.0.7-systemwv`（数字版本与 Aloha 版一致，后缀仅用于区分版本线）。
- 修正包内隐私协议、免责声明、开源许可中的内核表述，使其对 Aloha 版与无 Aloha 版都成立。
- 同步 README、决策基线、SPEC-244 说明与会话交接文档。
- 按操作者 2026-11-26 追加指令，把两个 1.0.7 安装包上传到 GitHub Release `v1.0.7`。

明确不做：

- 不把默认产品改为系统 WebView；不移除 Aloha 构建。
- 不支持 Android 8：不降 `minSdk`，不拆 Bergamot，不生成兼容包。
- 不承诺 systemWv 与 Aloha 功能 100% 齐平；不新增或补齐功能。
- 不重建 Aloha 1.0.7 包；不推送代码、不合并分支。GitHub Release 发布已由操作者 2026-11-26 追加授权并完成（见 AC-08）。
- 不改数据、权限、同步与安全边界。

## 5. 用户如何使用

1. 从构建产物或后续发布渠道取得 `巡页1.0.7-systemwv.apk`，安装到 Android 9 及以上设备。
2. 首次启动进入浏览器主页；可正常打开 HTTPS 站点、使用标签/收藏/历史/净读等既有能力。
3. 若设备上已安装 Aloha 1.0.7，可直接覆盖安装；若已安装 2.x debug 包，因版本号更低需先卸载（本地数据会丢失）。
4. 需要 Aloha 内核能力（内核级广告拦截、无痕隔离、视频原生钩子等）时，改装 Aloha 版。

## 6. 产品规则

- **同号**：同一 release 版本内，Aloha 包与无 Aloha 包的**数字版本号与 `versionCode` 必须一致**；无 Aloha 包的应用内版本名与文件名追加 `-systemwv`，仅用于区分版本线。
- **同签名**：两包必须使用同一签名证书，保证可互相覆盖安装。
- **按需构建**：默认只构建 Aloha 版；只有操作者明确要求时构建 systemWv 包。未构建不代表该线停更。
- **两线健康**：任何会进入主干的代码改动，提交前 Aloha 与 systemWv 两个 flavor 都必须至少编译通过。
- **如实降级**：systemWv 的已知能力差异必须继续按 SPEC-222 / LOG-222 的清单对外说明，不得宣称与 Aloha 等价。
- **旧系统**：现行包最低 Android 9（API 28）；不得向 Android 8 用户承诺可安装。
- **文案一致**：应用内与仓库文档对浏览器内核的描述必须同时适用于两条产品线。
- **失败可感知**：系统 WebView 缺失、被禁用或版本过旧导致页面无法加载时，必须给出明确错误，不得静默白屏冒充成功。

## 7. 重要状态与边界

| 情况 | 用户应该看到什么 | 数据或状态如何处理 |
| --- | --- | --- |
| 正常安装启动 | 浏览器主页，可打开 HTTPS | 与 Aloha 版共享同一包名与本地数据 |
| 已装 Aloha 1.0.7 后覆盖安装 | 正常升级，数据保留 | 同签名同版本，覆盖安装 |
| 已装 2.x debug 包 | 系统拒绝「版本低于已安装版本」 | 需先卸载；不自动清数据 |
| Android 8 设备 | 安装器直接拒绝（不满足最低系统） | 不产生任何安装 |
| 系统 WebView 缺失/被禁用/过旧 | 明确错误提示，可回退重试 | 不伪造加载成功 |
| 需要 Aloha 专属能力 | 按 SPEC-222 清单说明差异 | 不做静默降级欺骗 |

## 8. 验收标准

- [x] AC-01：执行 `:app:assembleSystemWvRelease --no-configuration-cache` 成功，产物为 `app/build/outputs/apk/systemWv/release/巡页1.0.7-systemwv.apk`。
- [x] AC-02：产物 `versionName=1.0.7-systemwv`（数字版本 1.0.7）、`versionCode=8`、`package=com.xunye.app`、`minSdk=28`；`apksigner verify` 通过，证书 SHA-256 与 `巡页1.0.7.apk` 一致。
- [x] AC-03：产物内不含 Aloha/Bromium 原生库（无 `libchrome*` / `libbromium*` 等），体积显著小于 Aloha 1.0.7 包。
- [x] AC-04：`:app:compileAlohaDebugKotlin` 与 `:app:compileSystemWvDebugKotlin` 均通过（两线不回归）。
- [x] AC-05：包内 `privacyPolicy.md` / `disclaimer.md` / `LICENSE.md` 的内核表述对两种版本都成立；README、决策基线、SPEC-244、会话交接已同步两线并存与按需构建规则。
- [x] AC-06：构建后 `version-release.properties` 为 **1.0.8 / code 9**，未跳号或回退。
- [ ] AC-07（如实记录，不伪造）：真机安装与 HTTPS 冒烟——本机无连接设备，本轮标未验证。
- [x] AC-08：GitHub Release `v1.0.7` 已发布，含 xunye-1.0.7.apk（148,767,014 字节）与 xunye-1.0.7-systemwv.apk（49,303,338 字节），均为 uploaded 状态。

## 9. 对话确认结果

- 2026-11-26：操作者选择「Aloha 与无 Aloha 两条正式线长期并存」「不用支持 Android 8，知道结论即可」「release 签名包 1.0.7；默认只构建 Aloha，未说明就不构建 systemWv」。
- 2026-11-26：Agent 完整复述后，操作者回复「确认，按 1.0.7 出包」。
- 2026-11-26：操作者追加「上传两个 1.0.7 版到 GitHub Release」，已完成 v1.0.7 发布。

## 10. Agent 开工自检

- [x] 范围、主流程和关键异常清楚且一致；
- [x] 每个目标都有 AC；
- [x] 所有实质不确定性已经在聊天框一次性暴露并确认；
- [x] Agent 已完整复述需求，任务下达者已针对该次复述回复「确认」；
- [x] 确认后无需求变化；
- [x] 已完成六类红色问题检查；产品范围扩大已由操作者当场批准并记录；
- [x] 没有把 Mock、静态 UI 或代码存在当作完成；
- [x] Spec 与宪章及引用的 `docs/` 没有冲突。

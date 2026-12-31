# PLAN-345 巡页 1.6 公开交付

Ready · 2026-12-31 · [规格](../features/SPEC-345.md) · [日志](../logs/LOG-345.md)

沿用 SPEC-345 已确认方案 A。git branch -vv 与 git rev-parse HEAD 显示 main 在 1b9ae7d，与远端 main、v1.5 一致。原工作区 git status --short 709 项，展开目录 711 个文件，暂存区为空。gh repo view 显示旧地址重定向至公开仓库 yanfan-cn/Xunye-Browser，管理权限可用。gh release list 和标签查询没有 v1.6。旧版两个附件 SHA-256 与本机留存 1.5 一致。LOG-344 记录 Aloha 定向 116 项通过、两版 Release 构建完成。没有本次安装或实机复测。

1. TC1 / AC1。用 git status -uall、git diff 和 python -B - 审核变动清单、敏感信息及二进制来源，检查新增文件。同步产品基线中已有的仓库地址和可见性事实。构建目录下准备本次文件清单及上传副本。使用本次提交专用的 GitHub noreply 邮箱，保留本机全局配置。git add --pathspec-from-file 指定清单，git diff --cached --check 检查暂存内容。仅在确认无无关文件及新敏感内容时 git commit，git push 至指定仓库 main，不强推。核对远端 SHA。
2. TC2 / AC2。使用 Get-FileHash、apksigner verify --verbose --print-certs 和 aapt2 dump badging 核对两个文件与 LOG-344。配套双语说明与 APK 暂存于忽略的构建目录。创建日志，再复核备用发布文件及范围。gh release create v1.6 --draft --target <提交> --notes-file <双语说明>，gh release upload v1.6 仅上传两个指定副本。gh api 按发布 ID 核验文件名、状态、大小、摘要。若网络中断先复查状态，避免重复上传或覆盖已有内容。
3. TC3 / AC3。核对无冲突后 gh release edit v1.6 --draft=false --latest，gh api 复核正式发布、标签对象、下载链接与远端 main，git status 核对收尾。本次仅提交及发布既有产物，不额外构建、Lint、跑单测或操作真机。不改其他发布。若提交后上传失败保留提交与草稿，不回写历史或删除他人文件。发布后日志追加核验结果，必要时单独提交文档并推送，不移动已发布标签。

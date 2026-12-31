# BiliPai Focus 怎么发布稳定版

## 确认哪些版本已经发给用户

先核对 [Focus 发布页](https://github.com/AIALRA-0/BiliPai_Focus/releases)、远端标签和上次正式 APK 的签名。源码里的版本号和 Git 标签只说明曾经准备过一个版本。只有公开版本页包含已签名的 APK 和对应证明时，才把它记为已发布。

按[版本规范](VERSIONING.md)设置 app/build.gradle.kts。同一个上游版本内递增 Focus 序号，换上游版本后从 1 开始。Android 升级序号必须大于以前用过的所有序号，包含已经打过标签的候选版。安装包沿用 com.android.purebilibili.focus 和已有证书。

## 哪些检查应当在打标签之前完成

1. 核对上次公开安装包至今的变化，更新 [CHANGELOG](../../CHANGELOG.md) 和中英文 README。在说明中列明上游版本。上游如为预览版，同时写明 alpha 或 beta。Focus 发布渠道仍为稳定版。
2. 将合并结果推送到现有集成分支。检查 Build 工作流中的质量检查、Focus 策略测试和 Dev 构建。通过本地设备复测起播、拖动进度、切换清晰度、返回、历史、分组、搜索和顶部标签。保留至少一台旧版设备用于更新测试。
3. 运行 Release 构建，检查 R8、DEX 方法大小、APK 的包名、升级序号、ABI 及签名。用已有正式版覆盖安装测试数据，验证登录、配置和数据库能继续使用。不要把签名文件、账户、设备日志或本地开发参数加入提交。

## GitHub 如何生成用户可见的安装包

[Build 工作流](../../.github/workflows/Build.yml)在受保护的版本标签上执行签名构建。标签必须是 v 加完整版本名，例如 v0.16.1.focus.1。工作流核对上个已发布 APK 的证书，收集 checksums.txt 和 build-metadata.json，再生成 build-provenance.intoto.jsonl 和 verification-metadata.json。在草稿内核对附件后才公开稳定版。

每个版本只附一份 BiliPai-Focus-版本名.apk。若操作中断，先确认标签、源码提交、草稿与已上传附件的哈希。需要补发时使用 Build 的 release_tag 与 expected_commit_sha 参数指向同一受保护标签。不可移动已发布的标签或替换内容不同的旧附件。

## 怎么知道客户端已经能升级

确认 GitHub 上的发布已公开、未标记为预发布。下载签名 APK 并核对 SHA-256、构建来源、签名证书和版本号。在保留的旧设备中使用应用内检查更新，核对显示的版本、下载、系统安装、启动、用户数据和播放结果。升级后再查一次更新，确认不会再要求安装相同版本。将证据和仍未通过的检查写入审计记录。

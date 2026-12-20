# 译报（RSS 段落翻译阅读器）

中文用户的"外文资讯简报"阅读器：**报纸风格排版 + 段落级翻译 + 翻译引擎自由切换**。

- 包名 / applicationId：`rss.reader.translation.ricky`
- 版本：v1.1（Debug）
- 开源协议：GPL-3.0（Copyright (C) 2026 Ricky，全文见 [LICENSE](LICENSE)）
- 交互设计参考：[Feeder](https://github.com/spacecowboy/Feeder) 与
  [Capy Reader](https://github.com/jocmp/capyreader)（均为 GPL-3.0 开源项目）

## 功能（v1.0）

- 内置 3 个英文订阅源（BBC News / 卫报国际版 / RFA 英语）；只播种一次，
  删除后不自动恢复（设置页可手动恢复）
- 订阅源管理集中在设置页：新增 / 删除 / 编辑地址 / ↑↓ 排序 / 链接导入 / 批量复制；
  **首页对订阅源只读**，排序持久化到 sortOrder 并即时应用到首页
- RSS 2.0 / Atom / JSON Feed 解析
- 首页右上角一键「清理所有文章」：文章、段落、译文缓存一并删除，仅保留订阅源与 AI 配置
- 订阅链接批量导入（粘贴即加）、一键复制全部订阅链接到剪贴板（备份/迁移）
- 正文提取（Jsoup 启发式）+ 段落切割（p / 标题 / 列表 / 引用 / 代码 / 图片）
- 文章图片按原位置内联显示：Coil 异步加载，**文字先渲染、图片渐进加载不阻塞 UI**；
  兼容 data-src 懒加载站点、相对地址解析、追踪像素过滤；feed 级 media:thumbnail 兜底
- 阅读页「重载正文」：重新提取段落（译文缓存保留，再翻零请求）
- 翻译引擎（无预设模板，全部用户自配）：
  自定义 AI —— OpenAI **Chat Completions** / **Responses** / Anthropic **Messages** 三协议
  （未选择默认引擎时自动使用第一个配置；Google 翻译已于 v1.1 移除，LLM 翻译质量更佳）
- 阅读模式：仅原文 / 上下对照 / 仅译文
- 段落左侧粗竖线 = 翻译开关：淡色线点按翻译、红色线点按收回；
  另有「✦ 翻译全文」与「收回翻译」整篇操作
- 译文本地缓存：收回再翻、二次阅读均零请求
- Feed 抓取 **UA 回退链**：记住每源成功的 UA → 中性 UA → 浏览器 UA
  （实测卫报 feed 对浏览器 UA 返回 403，必须回退）
- 报纸风格 UI：纸白/墨黑/报头红、衬线正文、报头日期线；深浅色跟随系统
- 界面语言与翻译目标语言固定简体中文；源语言自动检测、不限

## 提醒

- 自备AI API密钥，本人推荐Agnes AI （一定要注册国际版！！！国内版要实名加乱七八糟验证）免费账号10RPM完全够用一分不花。
- 涉政新闻不要用国内Ai服务，当心封号＋👮‍♂️喝茶一条龙，不听劝后果自负！！！
- 免费翻墙软件下载：[OpenRung](https://github.com/openrung/openrung-mobile-app/releases/latest/download/openrung-android.apk)
  
## 构建

```bash
# 依赖：JDK 17、Android SDK（platform 35 + build-tools 35.0.0）
./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

若无 wrapper，可用任意 Gradle 8.9+：`gradle assembleDebug`。
SDK 路径通过 `local.properties` 的 `sdk.dir` 或 `ANDROID_HOME` 环境变量指定。

## 技术栈

Kotlin · Jetpack Compose (Material 3) · Room · DataStore · OkHttp · Jsoup ·
Coroutines/Flow · KSP · minSdk 26 / targetSdk 35

## 说明与免责

- API Key 仅保存在本机 Room/DataStore，App 不内置任何 key；
- 抓取原文仅供个人阅读，请勿用于全文再分发；
- 本应用仅供个人学习使用。

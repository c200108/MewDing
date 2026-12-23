# 架构说明

面向想了解实现方式的开发者。只是使用萌叮的话，请看[使用指南](user-guide.md)。

## 公开范围

| 内容 | 是否公开 |
|:--|:--|
| Android 端 Kotlin 源码和单元测试 | 公开，在 `android/` |
| 隐私政策和文档 | 公开，在 `docs/` |
| 场景部分的 Unity 工程 | 不公开 |
| 宠物、场景、界面图片，音乐和音效 | 不公开 |
| 正式签名 | 不公开 |

因此这份源码**不能直接编译出完整的应用**，自己构建的包也无法覆盖安装官方版本。

## 技术选型

| 部分 | 使用 |
|:--|:--|
| 界面 | Kotlin 2.0、Jetpack Compose |
| 场景 | Unity 6，以库的形式嵌入首页 |
| 数据 | kotlinx.serialization，本地文件，敏感内容用 Android Keystore 加密 |
| 视频 | AndroidX Media3 |
| 系统版本 | 最低 Android 10（API 29），目标 Android 15（API 35），仅 arm64-v8a |

职责划分很简单：**Kotlin 管数据和规则，Unity 只管画面**。场景加载失败时，首页退回平面背景，其他功能照常工作。

## 目录

```text
android/app/src/main/java/com/mengding/app/
├─ data/      数据模型和本地存储
├─ logic/     规则：时间、宠物状态、萌点、经期、备份、更新
├─ notify/    提醒调度、通知和系统广播
├─ pet/       宠物绘制、常驻服务、桌面悬浮宠物
├─ ui/        Compose 界面
├─ unity/     与 Unity 场景通信
└─ widget/    桌面小组件
```

几个值得先看的文件：

- `logic/Actions.kt`：所有用户操作的唯一入口，界面、通知和小组件都从这里改数据
- `notify/Reminders.kt`：提醒引擎，始终只向系统登记最近的一个精确闹钟
- `logic/UpdateCheck.kt`、`logic/Updater.kt`：检查更新、下载和安装前校验
- `logic/System.kt`：备份的加密和解密

## 应用内更新

1. 读取 GitHub Releases 列表，失败时改读 `main` 分支根目录的 `update.json`。
2. 跳过草稿，在有安装包的版本里选最新的一个。
3. 下载后核对大小、SHA-256、包名、版本号和签名证书，全部一致才安装。

已经安装的旧版本依赖这些格式，改动发布流程之前请先看[发布规范](release-guide.md)。

## 单元测试

测试在 `android/app/src/test/`，覆盖规则、提醒、更新解析和界面计算。其中一部分要读取没有公开的素材，在本仓库里会失败，属于正常情况，所以仓库没有配置 Android 自动构建。

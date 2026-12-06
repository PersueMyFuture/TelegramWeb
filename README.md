# Telegram Android 无混淆构建

本仓库是 [Telegram Android 官方源码](https://github.com/DrKLO/Telegram) 的构建分支，目标只有一个：**产出无混淆（R8 全关）的 arm64-v8a APK**，方便调试、抓包、排查问题与二次研究。

- 所有产物使用仓库内的 `TMessagesProj/config/release.keystore` 签名
- 构建在 GitHub Actions 中进行，每次 push 自动触发
- 三个包名各自独立编译（独立 job，互不等待），构建完成后统一发布到 Releases

> 本仓库产物仅供学习、调试与兼容性测试使用，不是 Telegram 官方发行版。

## 三个包名与用途

| 文件 | 包名 | 用途 |
| --- | --- | --- |
| `Telegram-{version}-arm64.apk` | `org.telegram.messenger` | 原版 release 包。无混淆，走官方 FCM 推送通道（`google-services.json` 已包含该包名），适合日常使用与对照测试 |
| `Telegram-{version}-arm64-web.apk` | `org.telegram.messenger.web` | Telegram Web 的 standalone 构建，不依赖 GMS 也能独立运行，用于 Web 客户端相关测试 |
| `Telegram-{version}-arm64-TgxLogin.apk` | `org.telegram.messenger.beta` | 与 `.web` 相同的 standalone 构建，但**临时注入**第三方 Telegram X 的登录 API：可绕过官方付费短信登录限制，把验证码发送到其他已登录的 app；其余功能与 web 包相同 |

三者可以同时安装在同一台设备上，互不覆盖。

## 无混淆说明

- `minifyEnabled false`、`shrinkResources false`、R8 full mode 关闭，**不做任何代码混淆与资源压缩**
- 签名固定为仓库内 `release.keystore`，三个包共用
- ABI 固定为 `arm64-v8a`
- 未混淆的 APK 体积更大、启动略慢，但方法名/类名完整保留，便于调试与逆向分析

## .beta 包的临时改动

`.beta`（即 `TgxLogin` 包）在 CI 工作区内临时改写 `BuildVars.java` 的 `APP_ID` / `APP_HASH`，改用**第三方 Telegram X 的登录 API**，**不会提交回仓库**：

```java
public static int APP_ID = 21724;
public static String APP_HASH = "3e0cb5efcd52300aec5994fdfc5bdc16";
```

- 作用：绕过官方付费短信登录限制，验证码会发送到其他已登录的 app
- 只有 `.beta` 包注入这两个值；登录之外的其余功能与 `.web` 包完全相同
- `.web` 包仅改变 `applicationIdSuffix`，不碰 `BuildVars.java`
- 原版 `org.telegram.messenger` 包完全不动 `BuildVars.java`，使用官方 API 与 FCM

## 构建与发布

- 触发方式：push 到 `master` / `main` / `TGX-Login`，或手动 `workflow_dispatch`
- Actions 中会同时出现三个独立的编译 job：
  - `org.telegram.messenger (release)`
  - `org.telegram.messenger.web (standalone)`
  - `org.telegram.messenger.beta (standalone)`
- 三个 job 全部结束后，`Publish GitHub Release` 会把三个 APK 汇总到同一个 Release
- Release 标题为 `Telegram {version}`，正文包含构建形态、上游 commit、包名对照表与上游变更列表

## 版本与产物命名

版本号来自 `gradle.properties` 的 `APP_VERSION_NAME`，产物命名规则：

```
Telegram-{version}-arm64.apk            # org.telegram.messenger
Telegram-{version}-arm64-web.apk        # org.telegram.messenger.web
Telegram-{version}-arm64-TgxLogin.apk   # org.telegram.messenger.beta
```

## 签名

- keystore：`TMessagesProj/config/release.keystore`
- 密码、alias 通过 GitHub Secrets 注入：
  - `KEYSTORE_BASE64`
  - `RELEASE_STORE_PASSWORD`
  - `RELEASE_KEY_ALIAS`
  - `RELEASE_KEY_PASSWORD`

## 上游

- 上游仓库：<https://github.com/DrKLO/Telegram>
- 构建分支：`TGX-Login`（默认使用 `master`）

## 说明

- 所有临时改动只发生在 CI 的 checkout 工作区，提交历史中不包含 API 注入
- Release 包使用官方 FCM 通道；`google-services.json` 已包含 `org.telegram.messenger`、`org.telegram.messenger.beta`、`org.telegram.messenger.web` 三个包名
- 若用于自己的 Telegram 应用，请先替换为自己的 `api_id` / `api_hash`、签名与 `google-services.json`

# Telegram Android 无混淆构建

本仓库是 [Telegram Android 官方源码](https://github.com/DrKLO/Telegram) 的构建分支，目标只有一个：**产出无混淆的 arm64-v8a APK**，方便调试、抓包、排查问题与二次研究。

- 所有产物使用仓库内的 `TMessagesProj/config/release.keystore` 签名
- 构建在 GitHub Actions 中进行，每次 push 自动触发
- 三个包名各自独立编译（独立 job，互不等待），构建完成后统一发布到 Releases

> 本仓库产物仅供学习、调试与兼容性测试使用，不是 Telegram 官方发行版。

## 三个包名与用途

| 文件 | 包名 | 用途 |
| --- | --- | --- |
| `Telegram-{version}-arm64.apk` | `org.telegram.messenger` | 原版 release 包。无混淆，走官方 FCM 推送通道（`google-services.json` 已包含该包名），适合日常使用与对照测试 |
| `Telegram-{version}-arm64-web.apk` | `org.telegram.messenger.web` | Telegram Web 的 standalone 构建，不依赖 GMS 也能独立运行，用于 Web 客户端相关测试 |
| `Telegram-{version}-arm64-PcLogin.apk` | `org.telegram.messenger.beta` | 与 `.web` 相同的 standalone 构建，但**临时注入**官方 Pc 端登录 API：可绕过官方付费短信登录限制，把验证码发送到其他已登录的 app；其余功能与 web 包相同 |

三者可以同时安装在同一台设备上，互不覆盖。

## 无混淆说明

- `minifyEnabled false`、`shrinkResources false`，**不做任何代码混淆与资源压缩**
- 签名固定为仓库内 `release.keystore`，三个包共用
- ABI 固定为 `arm64-v8a`
- 未混淆的 APK 体积更大、启动略慢，但方法名/类名完整保留，便于调试与逆向分析

## .beta 包的临时改动

`.beta`（即 `PcLogin` 包）在 CI 工作区内临时改写 `BuildVars.java` 的 `APP_ID` / `APP_HASH`，改用**官方 Pc 端登录 API**，**不会提交回仓库**：

```java
public static int APP_ID = 2040;
public static String APP_HASH = "b18441a1ff607e10a989891a5462e627";
```

- 作用：绕过官方付费短信登录限制，验证码会发送到其他已登录的 app
- 只有 `.beta` 包注入这两个值；登录之外的其余功能与 `.web` 包完全相同
- `.web` 包仅改变 `applicationIdSuffix`，不碰 `BuildVars.java`
- 原版 `org.telegram.messenger` 包完全不动 `BuildVars.java`，使用官方 API 与 FCM

## 扫码登录（QR Login）

三个包都在登录页新增了二维码登录，入口是手机号输入页下方的 **Log in with QR code**：

- 二维码登录：在另一部已登录的 Telegram 里打开「设置 → 设备 → 关联桌面设备」，扫描本机二维码即可登录；账号开启二步验证时会接着弹出密码页，校验通过后完成登录
- 反向扫码：登录页的「Scan QR code」可打开摄像头，扫描其他设备展示的 `tg://login?token=...` 二维码来完成登录
- 本地相册：扫码界面支持从相册选图识别二维码（相册按钮），方便导入截图；已登录账号在「设备 → 关联桌面设备」的扫码页同样支持相册选图
- 二维码每 30 秒过期，界面在到期前 5 秒才重绘，避免扫到临期码；同时以 4 秒间隔轻量轮询登录状态，扫码确认后能快速进入下一步

实现要点（`TMessagesProj/src/main/java/org/telegram/ui/`）：

- `QRLoginSheet.java`：二维码登录的底部弹层，使用 `auth.exportLoginToken` 生成 `tg://login?token=` 二维码，`auth.importLoginToken` 处理扫码结果
- 收到 `auth.loginTokenMigrateTo` 后调用 `setDefaultDatacenterId` 切换默认 DC，保证后续的二步验证 `account.getPassword` / `auth.checkPassword` 在同一 DC 上完成
- 收到 `SESSION_PASSWORD_NEEDED` 时读取 `account.getPassword`，把 `TL_account.Password` 序列化后交给现有密码页（`LoginActivity.openPasswordPage`），复用官方 SRP 校验流程
- `auth.loginTokenSuccess` 直接把 `auth.authorization` 交给 `LoginActivity.onAuthSuccess`，与手机号登录走同一条落库/初始化路径
- `SessionsActivity.java` 的设备扫码入口改为带相册按钮

## 代理列表（分组 / 全选 / 剪贴板导入）

「设置 → 数据和存储 → 代理」列表做了改造：

- **IPv6 开关**挪到顶部「使用代理」开关下方，勾选后优先使用 IPv6 连接，失败自动回退 IPv4
- **分组依据**：列表顶部「Group By」下拉菜单可选「不分组（默认）/ 按最近连接时间 / 按可用性 / 按导入时间」
  - 不分组时按最近连接时间倒序平铺
  - 最近连接时间与导入时间：三天内 / 一周内 / 一月内 / 超过一月 / 从未
  - 可用性：优（延迟 < 200ms）/ 良（200–500ms）/ 差（> 500ms）/ 不可用
  - 选定分组依据后会展示该依据下全部组名（含空组），组名右侧显示条目数
- 每个分组标题右侧有 **Select all**，一键选中/取消整组；点标题折叠/展开该组，长按标题也能全选
- 底部新增 **Import from clipboard**：读取剪贴板中的 `tg://proxy?...` 链接（支持多行、逗号/分号/空格分隔）批量导入

实现要点：

- `TMessagesProj/src/main/java/org/telegram/ui/ProxyListActivity.java`：`buildProxyRows()` 负责分组与排序、`ProxyGroupCell` 是分组标题单元格、`importProxiesFromClipboard()` 处理批量导入
- `TMessagesProj/src/main/java/org/telegram/messenger/SharedConfig.java`：`ProxyInfo` 新增 `importTime` / `lastConnectedTime`，代理列表存储 schema 升到 v4（旧数据按「从未」处理）

## 构建与发布

- 触发方式：push 到 `Pc-Login`，或手动 `workflow_dispatch`（`master` / `main` 的提交不会触发构建）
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
Telegram-{version}-arm64-PcLogin.apk    # org.telegram.messenger.beta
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
- 构建分支：`Pc-Login`（默认使用 `master`）

## 说明

- 所有临时改动只发生在 CI 的 checkout 工作区，提交历史中不包含 API 注入
- Release 包使用官方 FCM 通道；`google-services.json` 已包含 `org.telegram.messenger`、`org.telegram.messenger.beta`、`org.telegram.messenger.web` 三个包名
- 若用于自己的 Telegram 应用，请先替换为自己的 `api_id` / `api_hash`、签名与 `google-services.json`

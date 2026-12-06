# Aerial + TVGuard

标准版和 Guard 版 APK 都从仓库内的 `tvguard-agent/` 构建 TVGuard，包名仍为 `app.orchard.tv`。TVGuard 和桌面共用进程。授权后，开机、安装覆盖、桌面恢复以及无障碍重新绑定都可以启动 TVGuard 的前台服务。系统清理进程后 Android 可重启前台服务，系统强行停止整个包或关停无障碍时仍受固件限制。

Aerial 停止检查、下载和安装应用内更新，也停用通过重装 APK 触发的自编译。壁纸和屏保的内容获取、TVGuard 的策略同步继续使用各自的服务。

## 构建

构建需要 JDK 17 和 Android SDK Platform 36。私有配置目录默认是 `local/`，可在 Git 忽略的 `local.properties` 中用 `aerial.localDir` 指定其他目录，例如 Seafile 同步目录。Windows 路径使用正斜杠。构建直接从该目录读取 `signing.properties`、备用的 `debug.keystore` 和 `tvguard-assets/`。安装脚本可从该目录的 `devices/default-adb-serial` 读取默认电视，显式设置 `TV` 时以它为准。

TVGuard 默认使用系统的 CA。若旧电视缺少服务端所需的 CA，或 TVGuard 服务端使用私有 CA，把受信任的 PEM 证书放在私有配置目录的 `tvguard-assets/tvguard/isrg_root_yr.pem` 后重新构建。

```powershell
.\gradlew.bat :app:assembleStandardRelease :app:assembleGuardRelease
```

原位覆盖安装需要与电视上已装 Aerial 相同的签名，并保持原 flavor。用 [签名配置说明](HANDOFF.md) 中的格式在私有配置目录设置 `signing.properties`。Android 6 只需要 APK。Android 9 及以上按交接说明一并安装相应的 dex metadata。

## 从独立 TVGuard 切换

先原位安装合包。保持当前的 Aerial 无障碍、通知监听和系统桌面配置。以下 PowerShell 命令把旧 TVGuard 的两个授权条目替换为合包的新组件，并保留列表中的其他条目。电脑需已连接指定电视的 ADB。

```powershell
$tv = '<电视 IP>:5555'
$package = 'app.orchard.tv'
$old = 'com.example.tvguard'

function Switch-TVGuardComponent($key, $class) {
    $current = (adb -s $tv shell settings get secure $key).Trim()
    if ($LASTEXITCODE) { throw "读取 $key 失败" }
    $new = "$package/$old.$class"
    $kept = $current -split ':' | Where-Object {
        $_ -and $_ -ne 'null' -and $_ -ne "$old/.$class" -and
        $_ -ne "$old/$old.$class" -and $_ -ne $new
    }
    adb -s $tv shell settings put secure $key ((@($kept) + $new) -join ':')
    if ($LASTEXITCODE) { throw "写入 $key 失败" }
}

adb -s $tv shell pm grant $package android.permission.WRITE_SECURE_SETTINGS
if ($LASTEXITCODE) { throw '授予系统设置权限失败' }
adb -s $tv shell appops set $package SYSTEM_ALERT_WINDOW allow
if ($LASTEXITCODE) { throw '授权悬浮窗失败' }
adb -s $tv shell am force-stop $old
if ($LASTEXITCODE) { throw '停止独立版 TVGuard 失败' }
Switch-TVGuardComponent enabled_notification_listeners GuardNotificationListener
Switch-TVGuardComponent enabled_accessibility_services GuardAccessibilityService
adb -s $tv shell settings put secure accessibility_enabled 1
adb -s $tv shell am start -n "$package/.MainActivity"
```

独立版按原流程配置后，设备凭据和服务端 URL 已保存在系统设置中，合包可直接读取。题库缓存等应用私有数据会重新生成。若使用设备管理员，在电视的系统设置中单独激活合包的 TVGuard 管理组件。

从 PWA 确认同一台设备重新上线，测试计时、封锁和答题，再检查待机唤醒及重启。保留独立 TVGuard 作为回退。回退时，停用合包中的 TVGuard 无障碍和通知监听，重新授权独立 TVGuard 的对应组件，然后启动 `com.example.tvguard/.SetupActivity`。

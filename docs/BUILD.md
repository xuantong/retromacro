# 构建和签名

[玩家安装指南](INSTALL.md) · [开发与测试](../CONTRIBUTING.md)

## 本地测试

准备 JDK 17、Android SDK Platform 35 和 Build Tools 34.0.0。配置 ANDROID_HOME，或在未提交的 local.properties 中设置 sdk.dir。仓库包含 Gradle Wrapper。

```powershell
# Windows PowerShell
.\gradlew.bat :app:assembleDebug
```

```bash
# macOS / Linux
bash ./gradlew :app:assembleDebug
```

测试包位于 `app/build/outputs/apk/debug/app-debug.apk`。也可用 Android Studio 打开项目，选择 app 的 debug 变体，连接自己的测试机后点 Run。仓库内的开发签名是公开的，不能用来证明发行包身份。调试版包含诊断广播，仅在自己的开发环境使用。

## 维护者发布

正式版使用独立私钥。先按照 [Android 签名文档](https://developer.android.com/studio/publish/app-signing)创建并备份自己的密钥库。密钥文件保存在仓库以外，升级沿用同一签名。构建不会自动上传或发布。

| 环境变量 | 内容 |
|---|---|
| RETROMACRO_STORE_FILE | 仓库外密钥库的绝对路径 |
| RETROMACRO_STORE_PASSWORD | 密钥库口令，通过本机提示或私密环境注入 |
| RETROMACRO_KEY_ALIAS | 密钥别名，默认 retromacro |
| RETROMACRO_KEY_PASSWORD | 私钥口令，默认与密钥库相同 |

以下示例适用于密钥库和私钥使用相同口令的情况。不要把口令写进源码或命令历史。

```powershell
$env:RETROMACRO_STORE_FILE = Read-Host '密钥库绝对路径'
$env:RETROMACRO_KEY_ALIAS = 'retromacro'
$secret = Read-Host '密钥库密码' -AsSecureString
try {
    $env:RETROMACRO_STORE_PASSWORD = [System.Net.NetworkCredential]::new('', $secret).Password
    .\gradlew.bat --no-daemon :core:test :app:lintDebug :app:assembleRelease
    if ($LASTEXITCODE) { throw '构建失败' }
    $apk = 'app/build/outputs/apk/release/app-release.apk'
    & "$env:ANDROID_HOME/build-tools/34.0.0/apksigner.bat" verify --print-certs $apk
    if ($LASTEXITCODE) { throw '签名验证失败' }
    Get-FileHash -Algorithm SHA256 -LiteralPath $apk
} finally {
    $env:RETROMACRO_STORE_PASSWORD = $null
    $env:RETROMACRO_STORE_FILE = $null
    $env:RETROMACRO_KEY_ALIAS = $null
    $secret.Dispose()
}
```

未提供密钥库时，assembleRelease 仍会生成 `app-release-unsigned.apk`，仅用于构建检查。发布前核对证书指纹、包名和版本，将签名 APK 和 SHA-256 一同提供给玩家。请勿分发 debug、unsigned、一次性测试签名包或密钥库。

## 本地回归

```powershell
.\gradlew.bat :core:test :core:guardianCatalog :app:assembleDebug :app:lintDebug :app:assembleRelease
python -m unittest discover -s scripts
```

在仅有电脑的情况下，上述检查不连接手机。首次授权流程、覆盖安装和游戏内动作仍需单独做设备验收。

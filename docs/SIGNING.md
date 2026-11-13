# 正式签名与升级

## 生成

在新机器上由开发方执行：

```powershell
.\scripts\generate-signing-key.ps1
```

默认输出到用户目录外的 `.jinghe-keys\jinghe-release.jks`，脚本不会覆盖已有密钥，也不把口令写入项目。生成后必须：

1. 做两份离线备份。
2. 把口令保存到受控密码库。
3. 记录证书 SHA-256 指纹。
4. 后续所有升级继续使用同一密钥。

## 构建

只在当前 PowerShell 会话设置以下环境变量：

```powershell
$env:JINGHE_KEYSTORE_PATH='C:\Users\<user>\.jinghe-keys\jinghe-release.jks'
$env:JINGHE_KEYSTORE_PASSWORD='<口令>'
$env:JINGHE_KEY_ALIAS='jinghe-release'
$env:JINGHE_KEY_PASSWORD='<口令>'

.\gradlew.bat :app:assembleRelease :merchant:assembleRelease
.\scripts\verify-release.ps1
```

两个 App 必须共用同一长期签名密钥，但 `applicationId` 不同。没有设置签名变量时，Gradle 仍能构建未签名 release 用于内部检查，但该文件不得交付安装。

## 安全约束

- `.jks`、`.keystore`、`.p12`、`.pem`、`.key` 和 `secrets.properties` 已加入 `.gitignore`。
- 聊天、工单、日志和仓库中不得出现签名口令。
- 不要把密钥放进线上仓库的“备份”；使用离线介质或组织密码库。

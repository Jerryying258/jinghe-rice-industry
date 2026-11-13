# 运维手册

## 数据目录

通过 `JINGHE_DATA_DIR` 指定，默认 `runtime-data`。目录结构：

```text
runtime-data/
  jinghe.db
  images/products/
  images/payment/
  backups/jinghe-backup-yyyyMMdd-HHmmss.zip
```

不要将 `runtime-data`、备份、签名密钥或含个人信息的数据库提交到 Git。

服务环境变量：

| 变量 | 默认值 | 说明 |
| --- | --- | --- |
| `PORT` | `8080` | HTTP 监听端口 |
| `JINGHE_DATA_DIR` | `runtime-data` | 数据库、图片和备份目录 |
| `JINGHE_SEED_DEMO` | `true` | 首次空库是否写入演示商品；正式环境设为 `false` |
| `JINGHE_NEW_PASSWORD` | 无 | 仅供重置脚本短暂传入，不写入持久配置 |

## 首次部署

1. 启动服务。
2. 打开商户端，设置 `boss` 的密码。
3. 在商户端配置起送额、配送费和收款二维码。
4. 创建正式分类、商品与 SKU。
5. 将 `JINGHE_SEED_DEMO` 设为 `false` 后重建正式数据目录，避免演示商品进入生产。

## 备份

- 自动：每天 00:15（Asia/Shanghai）生成 ZIP，保留 7 天。
- 手动：商户端“我的 -> 数据备份 -> 立即生成备份”。
- 内容：`database/jinghe.db`、`images/`、`payment/`。
- 服务器外副本：云存储就绪后，由部署层同步 `runtime-data/backups`，不能只依赖同一台服务器磁盘。

## 恢复验证

```powershell
.\scripts\restore-backup.ps1 -BackupPath .\runtime-data\backups\jinghe-backup-20261113-001500.zip
```

脚本只解压到新建且为空的隔离目录，并校验 ZIP 路径不会越界。随后以恢复目录作为 `JINGHE_DATA_DIR` 启动测试服务，检查：

1. `/health` 返回 `ok`。
2. 商户可登录，商品数量和历史订单正确。
3. 商品图与收款码可访问。
4. 测试环境中执行一次查询，不执行生产写操作。

## 重置老板密码

```powershell
.\scripts\reset-merchant-password.ps1
```

脚本通过安全输入读取密码并交给服务端 BCrypt 重新哈希，不把密码写入 App 或数据库明文。

## 正式签名

开发者生成一个长期保存的 APK 签名密钥，客户端和商户端可共用签名主体，但必须使用不同 `applicationId`。后续发布只能使用同一密钥。生成、构建和核验步骤见 [SIGNING.md](SIGNING.md)；密钥和口令必须放在受控密码库或离线介质里。

## 上线前检查

- 正式域名 HTTPS 已生效，两个 App 的服务地址指向正式服务。
- 云服务器磁盘、SQLite WAL 文件和备份目录有监控。
- 服务器外备份同步成功，并完成至少一次隔离恢复。
- 两台 Android 8.0+ 真机按 [ACCEPTANCE.md](ACCEPTANCE.md) 逐项验收。
- 商户端和客户端 APK 均由正式密钥签名并校验 `applicationId`。

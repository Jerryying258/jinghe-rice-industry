# 京禾米业第一版架构

## 1. 工程边界

```text
shared       纯 Kotlin 领域模型、状态机、校验和 REST DTO
server       Ktor + SQLite，唯一的业务数据和事务权威
app          京禾米业客户端，applicationId=com.jinghe.rice.customer
merchant     京禾米业商户端，applicationId=com.jinghe.rice.merchant
```

两个 Android 应用均使用 Compose + Material 3，最低 Android 8.0（API 26），只支持竖屏。两个应用只通过 REST 修改服务端数据，不能直接访问 SQLite。

## 2. 服务端原则

- SQLite 开启 WAL、外键和 busy timeout。
- 接单在单个事务内完成订单状态校验、逐 SKU 条件扣减和预占记录；任一 SKU 不足则整单回滚。
- 取消、确认付款、退款及注销同样使用事务和版本校验。
- 金额只使用 `Long` 分；时间以 UTC ISO-8601 保存，客户端按 Asia/Shanghai 展示。
- 每个客户订单有唯一 `client_order_id`，重复提交返回原订单。
- 会话以不可预测随机令牌标识，数据库只保存令牌的 SHA-256 摘要。
- 图片保存到受限数据目录，文件名采用随机 ID；备份包含数据库、商品图片和收款码。
- 短信验证码通过 `SmsVerificationGateway` 预留接入点；第一版实现明确返回未启用。

## 3. 订单状态机

```text
PENDING_ACCEPT --商户接单/预占库存--> PENDING_PAYMENT
PENDING_ACCEPT --客户取消/商户拒绝/超 72h--> CANCELLED
PENDING_PAYMENT --客户申报付款--> PENDING_CONFIRM
PENDING_PAYMENT --取消申请获同意/商户取消--> CANCELLED，释放库存
PENDING_CONFIRM --商户确认收款--> COMPLETED
```

进入 `PENDING_CONFIRM` 后没有取消出口，库存不释放。退款只改变金额标识，不恢复库存，主状态仍为 `COMPLETED`。

## 4. 前后台刷新

Android 应用页面进入前台时立即刷新，可见期间每 60 秒拉取一次。界面提示在 22:00 至次日 06:00 保持可见，但声音和振动关闭；服务端不依赖离线推送。

## 5. 本地运行

```powershell
$env:JAVA_HOME='E:\IntelliJ IDEA\IntelliJ IDEA 2024.1.2\jbr'
.\gradlew.bat :server:run
.\gradlew.bat :app:installDebug
.\gradlew.bat :merchant:installDebug
```

模拟器访问宿主机服务使用 `http://10.0.2.2:8080/`；真机需在客户端和商户端设置页填入同一局域网服务地址。

首次启动商户端时设置老板密码，账号固定为 `boss`。之后由运维调用重置脚本，不提供 App 内找回密码。

## 6. 数据与恢复

服务端运行目录由 `JINGHE_DATA_DIR` 指定，默认是仓库外的 `runtime-data`。每日 `00:15` 创建 ZIP 备份，保留 7 天。部署到服务器后把备份目录同步至服务器外云存储；恢复使用 `scripts/restore-backup.ps1`，并在隔离目录执行健康检查。

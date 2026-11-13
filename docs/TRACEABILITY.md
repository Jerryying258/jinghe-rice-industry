# 需求追踪矩阵

状态说明：

- `已实现/已验证`：当前工作区存在实现，并有构建、Lint、接口或自动化测试证据。
- `已实现/待设备`：代码与构建通过，但仍需 Android 8.0 真机验证交互和视觉。
- `外部待办`：依赖用户资源、凭据或正式环境。

## 工程与账号

| 基线要求 | 实现位置 | 当前证据 |
| --- | --- | --- |
| 两个独立 App、不同 applicationId | `app/`、`merchant/` | `aapt` 核验为 `com.jinghe.rice.customer`、`com.jinghe.rice.merchant` |
| Android 8.0+、手机竖屏 | 两个 `build.gradle.kts`、Manifest | minSdk 26、portrait 清单与 release/debug 构建通过 |
| Kotlin + Compose + Material 3 | 两个 App | Lint 与 debug/release 构建通过 |
| Ktor + SQLite、WAL/外键/事务 | `server/` | 真实服务启动、事务测试通过 |
| 共享 DTO、状态机与网络层 | `shared/`、`android-common/` | 共享测试、App 编译通过 |
| 客户姓名+手机号登录并保持 | `CustomerApp`、`Session` | 接口测试、无实际到期会话实现 |
| 商户固定账号、首次设置密码、修改与运维重置 | `MerchantApp`、`Routes`、脚本 | 密码哈希、修改接口、重置脚本与吊销会话 |
| 隐私政策首次同意 | 两个 App 启动页 | 代码与 Lint 检查 |
| 最小权限 | 两个 Manifest | 仅 INTERNET、VIBRATE |
| 关闭 App 云备份以防止令牌外泄 | 两个 Manifest | release/debug merged manifest 均为 `allowBackup=false` |
| 短信验证预留 | `SmsVerificationGateway` | 第一版实现返回未启用 |

## 商品与库存

| 基线要求 | 实现位置 | 当前证据 |
| --- | --- | --- |
| SPU + SKU、整数库存、独立价格 | `CatalogRepository`、商户商品页 | 目录规则测试 |
| 一级分类增改删、删除后归未分类 | 商户分类管理、SQLite 外键 | `CatalogRulesTest` |
| 1 至 5 张图、首图封面、商品压缩预算 | `ImageStorage`、客户端图库 | 图片测试验证 ≤500 KB；数量上限由服务端校验 |
| 手动下架必须原因且补货不自动上架 | 商户批量/单品操作 | `CatalogRulesTest` |
| 售罄自动下架、补货自动上架 | 接单/补货事务 | `CatalogRulesTest`、库存测试 |
| 客户端展示售罄但不可购买 | 客户端商品卡片、SKU 按钮 | 服务端返回 SOLD_OUT；UI 禁用加购，App 编译/Lint 通过 |
| 有历史订单后删除改为归档 | 商品归档、订单快照表 | `order snapshots survive product edits and archive` |
| 商品改名改价归档不改变历史订单 | `order_item` 快照 | 上述接口测试 |

## 订单与库存

| 基线要求 | 实现位置 | 当前证据 |
| --- | --- | --- |
| 提交订单不占库存 | `OrderRepository.create` | 库存在提交前后不变的接口测试 |
| 接单整单原子预占、任一不足全部回滚 | `OrderRepository.accept` | 双 SKU 库存不足回滚测试 |
| 待接单取消/拒绝/超 72h 不释放库存 | 状态机与定时规则 | 状态机、取消和定时测试 |
| 接单后取消申请同意释放库存 | `decideCancelRequest` | 取消申请库存恢复测试 |
| 商户主动取消释放库存 | `cancelByMerchant` | 主动取消库存测试 |
| 申报付款后不能取消、库存不释放 | 状态机与接口状态校验 | 状态机测试 |
| 确认收款直接完成 | `confirmPayment` | 全流程接口测试 |
| 一次性线下退款、主状态保持完成 | `refund` | 全流程、重复退款冲突与库存不恢复测试 |
| 待接单 72h 自动取消 | 定时规则 | 定时规则测试 |
| 申报付款 24h/72h 提醒与异常 | `payment_reminder`、商户查询 | 提醒游标、客户不消耗商户提醒、异常测试 |
| `clientOrderId` 幂等 | 订单唯一键与创建事务 | 重复提交返回同一订单测试 |
| 手动下架/归档后已有订单仍可接单 | 接单 SQL 库存条件 | 下架后接单与取消恢复测试 |

## 客户端与商户端

| 基线要求 | 当前状态 |
| --- | --- |
| 分类浏览、商品详情、多图、多 SKU 购物车 | 已实现/待设备 |
| 地址簿增改删、配送资料、自由送达时间 | 已实现/待设备 |
| 起送额与配送费由服务端校验 | 已实现/已验证 |
| 客户订单、付款码、支付申报、取消申请 | 已实现/待设备 |
| 商户工作台、统计、商品/分类/图片管理 | 已实现/待设备 |
| 商户订单接单、拒单、取消处理、核款、退款 | 已实现/待设备 |
| 前台轮询、恢复刷新、新订单声音/振动、夜间静默 | 已实现/待设备 |
| 注销限制与订单匿名化 | 已实现/已验证 |
| 401 自动回登录、错误服务地址可返回修改 | 已实现/已编译 |
| 两个 APK 安装与真实触摸流程 | 外部待办：Android 8 真机 |

## 统计与运维

| 基线要求 | 实现位置 | 当前证据 |
| --- | --- | --- |
| 今日/7 天/30 天完成单数、销售额、退款额 | `statistics`、商户工作台 | 三区间统计测试 |
| 每日 ZIP、保留 7 天 | `BackupService`、后台任务 | 真实 ZIP 生成与自动清理代码 |
| 数据库、图片、收款码均备份 | `BackupService` | ZIP 条目自动化测试 |
| 恢复脚本与隔离验证 | `scripts/restore-backup.ps1` | 真实备份隔离解压、8081 启动通过 |
| 服务器外云存储 | `docs/OPERATIONS.md` | 外部待办：云存储凭据 |
| 正式 APK 签名 | `docs/OPERATIONS.md` | 外部待办：用户保管正式密钥 |

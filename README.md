# 京禾米业

京禾米业是一套面向单门店米业商户的移动订单管理方案，覆盖商品展示、购物车下单、库存预占、线下支付确认、订单履约、售后退款和经营统计等核心业务。

系统由客户 Android 端、商户 Android 端和 Kotlin 服务端组成。客户通过手机浏览在售商品并完成下单，商户在独立应用中管理商品、处理订单和查看经营数据，两端共享同一套服务端业务规则和订单数据。

> 当前状态：服务端已部署并进入试运行阶段，Android 双端已完成主要功能开发和联调。公开仓库不包含业务服务地址、账号凭据、运行数据或支付信息。

## 功能预览

| 客户选购 | 商户工作台 |
| --- | --- |
| ![客户首页](docs/images/customer-home.png) | ![商户工作台](docs/images/merchant-dashboard.png) |

## 核心功能

### 客户 Android 端

- 按一级分类浏览商品，查看商品图片、产地、保质期、储存方式、SKU、重量和价格。
- 支持多商品、多 SKU 购物车，自动计算商品小计、配送费、起送条件和订单总额。
- 首单可完善收货人、联系电话、配送地址和期望送达时间，并保存常用地址。
- 创建订单后由商户接单，客户可查看待接单、待支付、待确认、已完成和已取消状态。
- 待支付订单支持查看商户收款码、申报线下付款；支持直接取消或提交带原因的取消申请。
- 订单详情展示商品快照、金额、状态时间和历史操作记录。
- 支持账号注销；存在未完成订单时禁止注销，注销后历史订单中的个人信息进行匿名化处理。

### 商户 Android 端

- 工作台集中展示今日完成单数、商品销售额、退款金额、待接单和付款核实提醒。
- 管理一级分类、SPU、SKU、价格、库存、商品图片和上下架状态。
- 支持商品批量上下架、售罄自动下架、补货自动上架和手动下架原因记录。
- 按状态筛选订单，完成接单、拒单、主动取消、取消申请审批和收款确认。
- 对已完成订单登记一次全额或部分线下退款，并记录退款金额、时间和原因。
- 查看今日、近 7 天和近 30 天的完成订单数、商品销售额与退款金额。
- 配置起送金额、配送费、收款二维码，并支持数据备份和账号安全管理。

### 服务端

- 统一提供客户、商户、商品、订单、地址、统计、图片和备份 REST API。
- 商户接单时整单原子预占库存；任一 SKU 不足时整单回滚，不支持部分接单。
- 根据订单状态执行库存释放、付款申报、收款确认、退款和异常检测。
- 使用客户端订单标识保证下单幂等，重复提交不会生成重复订单。
- 待接单订单超过 72 小时自动取消；付款申报后按 24 小时提醒、72 小时异常规则处理。
- 商品改名、改价、改规格或归档后，历史订单仍使用下单时的商品快照。
- 每日生成包含数据库、商品图片和收款码的 ZIP 备份，并自动清理超过保留期的备份。

## 业务流程

```mermaid
flowchart LR
    A[客户浏览商品] --> B[加入购物车]
    B --> C[填写配送信息]
    C --> D[提交订单]
    D --> E[商户接单并预占库存]
    E --> F[客户线下扫码付款]
    F --> G[客户申报已付款]
    G --> H[商户核实收款]
    H --> I[订单完成]
    E -->|库存不足| E1[整单失败并回滚]
    D -->|客户取消 / 商户拒单 / 超时| J[订单取消]
    E -->|客户申请或商户主动取消| J
    I -->|已完成订单| K[线下退款与经营统计]
```

订单主要状态及流转规则：

```text
PENDING_ACCEPT --商户接单/预占库存--> PENDING_PAYMENT
PENDING_ACCEPT --客户取消/商户拒单/超过 72 小时--> CANCELLED
PENDING_PAYMENT --客户申报付款--> PENDING_CONFIRM
PENDING_PAYMENT --取消申请通过/商户取消--> CANCELLED，释放库存
PENDING_CONFIRM --商户确认收款--> COMPLETED
```

退款只登记金额、时间和原因，不恢复库存，订单主状态仍为已完成。

## 工程结构

```text
app                 客户 Android 应用
merchant            商户 Android 应用
android-common      双端共享的网络、会话、购物车与 Compose 组件
shared              共享 DTO、输入校验、金额规则和订单状态机
server              Ktor + SQLite 业务服务
docs                API、架构、验收、运维和设计文档
scripts             签名、备份恢复和密码重置脚本
```

两个 Android 应用分别生成独立 APK，只能通过 REST API 访问服务端，不直接连接数据库。

## 技术栈

- Android：Kotlin、Jetpack Compose、Material 3
- 服务端：Kotlin、Ktor、SQLite、Kotlin Serialization
- 数据保障：SQLite WAL、外键、事务、状态机、幂等键和版本校验
- 安全能力：BCrypt 密码哈希、Bearer 会话令牌、角色与数据归属校验
- 测试：JUnit、Ktor 接口测试、Paparazzi Compose 截图测试
- 构建：Gradle 多模块工程，最低 Android 8.0（API 26）

## 业务与数据保障

- 金额统一使用整数“分”存储和计算，避免浮点误差。
- 时间以 UTC 保存，客户端按 Asia/Shanghai 显示。
- 所有订单写操作经过服务端状态机、事务和版本校验。
- 客户只能访问自己的地址和订单；客户与商户接口具有独立角色边界。
- 两个 App 均采用最小权限，仅申请联网和必要的振动权限。
- 图片保存到受限目录并使用随机文件名，超出移动端大小预算时自动压缩。
- 数据库、商品图片和收款码支持自动备份、手动备份、保留期清理及隔离恢复。

## 本地运行

环境要求：

- JDK 17，包含 `javac` 和 `jlink`
- Android SDK Platform 34、Build Tools 34
- Android Studio 或 IntelliJ IDEA

启动服务端：

```powershell
.\gradlew.bat :server:run
```

构建 Android 应用：

```powershell
.\gradlew.bat :app:assembleDebug :merchant:assembleDebug
```

运行自动化测试：

```powershell
.\gradlew.bat :shared:test :server:test
```

调试 APK 输出：

- `app/build/outputs/apk/debug/app-debug.apk`
- `merchant/build/outputs/apk/debug/merchant-debug.apk`

模拟器访问本机服务时使用 `http://10.0.2.2:8080/`；真机联调时，在 App 的服务地址设置中填写可访问的局域网或 HTTPS 地址。

## 文档

- [系统架构](docs/ARCHITECTURE.md)
- [REST API](docs/API.md)
- [设计系统](docs/DESIGN_SYSTEM.md)
- [验收记录](docs/ACCEPTANCE.md)
- [部署与运维](docs/OPERATIONS.md)
- [签名与发布](docs/SIGNING.md)
- [项目结构](docs/PROJECT_STRUCTURE.md)

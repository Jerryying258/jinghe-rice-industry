# 京禾米业

按《项目需求与程序设计基线》实现的第一版本地工程，包含：

- `app`：京禾米业客户端，`com.jinghe.rice.customer`
- `merchant`：京禾米业商户端，`com.jinghe.rice.merchant`
- `server`：Ktor + SQLite 业务服务
- `shared`：REST DTO、金额校验和订单状态机
- `android-common`：两 App 共享的网络、会话和视觉组件

详细设计与契约见 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)、[docs/API.md](docs/API.md) 和 [docs/DESIGN_SYSTEM.md](docs/DESIGN_SYSTEM.md)。逐条基线覆盖情况见 [docs/TRACEABILITY.md](docs/TRACEABILITY.md)。

## 环境

- JDK 17 完整版（必须包含 `javac` 和 `jlink`）
- Android SDK Platform 34、Build Tools 34
- 本机 IntelliJ IDEA / Android Studio

在 IDEA 的 Gradle 设置中把 Gradle JVM 选为完整 JDK 17。仅含运行时模块的 JBR 不能执行 AGP 的 `jlink` 转换。

## 启动服务

```powershell
.\gradlew.bat :server:run
```

默认数据目录为仓库外的 `runtime-data`，首次进入商户端设置 `boss` 密码。开发环境默认写入演示分类和商品；生产环境可设置 `JINGHE_SEED_DEMO=false`。

模拟器服务地址默认为 `http://10.0.2.2:8080`。真机在 App 的“服务地址”里填写电脑局域网 IP 或正式 HTTPS 地址。

## 构建与测试

```powershell
.\gradlew.bat :shared:test :server:test
.\gradlew.bat :app:assembleDebug :merchant:assembleDebug
```

APK 输出：

- `app/build/outputs/apk/debug/app-debug.apk`
- `merchant/build/outputs/apk/debug/merchant-debug.apk`

调试 APK 仅用于本地联调。正式交付必须使用同一正式密钥重新签名，并确保密钥不在 Git 仓库内。生成与核验流程见 [docs/SIGNING.md](docs/SIGNING.md)。

## 本地数据与备份

服务每日备份到数据目录的 `backups`，保留 7 天。商户端也可以手动生成。恢复与密码重置流程见 [docs/OPERATIONS.md](docs/OPERATIONS.md)。

# REST API 契约

所有请求与响应为 JSON，金额单位是“分”，时间为 UTC ISO-8601。除健康检查、初始化状态和登录外，请求使用 `Authorization: Bearer <token>`。

## 公共与认证

| 方法 | 路径 | 用途 |
| --- | --- | --- |
| GET | `/health` | 健康检查 |
| GET | `/api/bootstrap` | 是否已设置商户密码 |
| POST | `/api/setup/merchant` | 首次设置固定 `boss` 账号密码 |
| POST | `/api/auth/customer` | 姓名和手机号登录/注册 |
| POST | `/api/auth/merchant` | 商户密码登录 |
| POST | `/api/logout` | 吊销当前会话 |

## 客户端

| 方法 | 路径 | 用途 |
| --- | --- | --- |
| GET | `/api/customer/categories` | 一级分类 |
| GET | `/api/customer/products` | 在售 SPU 与 SKU |
| GET | `/api/customer/products/{id}` | 商品详情 |
| GET/POST | `/api/customer/addresses` | 地址簿 |
| PUT/DELETE | `/api/customer/addresses/{id}` | 修改/删除地址 |
| GET | `/api/customer/store-config` | 起送额、配送费、收款码 |
| GET/POST | `/api/customer/orders` | 我的订单/创建订单 |
| GET | `/api/customer/orders/{id}` | 订单详情 |
| PATCH | `/api/customer/orders/{id}/delivery` | 接单前修改配送资料 |
| POST | `/api/customer/orders/{id}/cancel` | 待接单直接取消 |
| POST | `/api/customer/orders/{id}/cancel-request` | 待支付申请取消 |
| POST | `/api/customer/orders/{id}/declare-payment` | 申报已线下付款 |
| DELETE | `/api/customer/account` | 无未完成订单时注销并匿名化历史订单 |

创建订单请求必须带客户端生成的 `clientOrderId`。服务端返回的是整单口径结果：库存/起送额/配送资料任一校验失败均不建单。

## 商户端

| 方法 | 路径 | 用途 |
| --- | --- | --- |
| GET/POST | `/api/merchant/categories` | 分类列表/新增 |
| PUT/DELETE | `/api/merchant/categories/{id}` | 修改/删除分类 |
| GET/POST | `/api/merchant/products` | 全部商品/新增 |
| PUT/DELETE | `/api/merchant/products/{id}` | 更新/归档商品 |
| POST | `/api/merchant/products/{id}/off-shelf` | 手动下架 |
| POST | `/api/merchant/products/{id}/on-shelf` | 手动上架 |
| POST | `/api/merchant/products/bulk-listing` | 批量上下架 |
| POST | `/api/merchant/products/{id}/images` | 上传商品图片（multipart） |
| DELETE | `/api/merchant/products/{id}/images/{imageId}` | 删除商品图片 |
| GET | `/api/merchant/orders` | 订单列表，可按状态/异常筛选 |
| POST | `/api/merchant/orders/{id}/accept` | 原子接单 |
| POST | `/api/merchant/orders/{id}/reject` | 拒单 |
| POST | `/api/merchant/orders/{id}/cancel` | 接单后、申报付款前取消 |
| POST | `/api/merchant/orders/{id}/cancel-decision` | 处理取消申请 |
| POST | `/api/merchant/orders/{id}/confirm-payment` | 人工确认收款 |
| POST | `/api/merchant/orders/{id}/refund` | 一次性线下退款 |
| GET | `/api/merchant/statistics?range=TODAY|DAYS_7|DAYS_30` | 经营统计 |
| GET/PUT | `/api/merchant/store-config` | 起送额和配送费 |
| POST | `/api/merchant/payment-qr` | 上传收款二维码 |
| GET | `/api/merchant/backups/latest` | 最近备份状态 |

## 错误码

业务错误返回 HTTP 4xx/5xx 和 `{ "code": "...", "message": "..." }`。典型错误包括 `STOCK_INSUFFICIENT`、`INVALID_STATE`、`MINIMUM_NOT_MET`、`CANCEL_REQUEST_EXISTS`、`ALREADY_REFUNDED`、`UNFINISHED_ORDERS`。

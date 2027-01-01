# 在线购物系统

Vue3与Element Plus前端，Spring Boot与H2后端，源码位于`project/mvp-v1.0`。已完成第一至五轮迭代及V6.0功能退役，系统收敛至挑战C完成后的干净基线。

## 迭代功能

| 轮次 | 验收内容 |
| --- | --- |
| 首轮 | 访客浏览商品；客户注册登录；商品发布与图片上传（原购买意向、口令码、FIFO队列与交易冻结已于V6.0退役）。 |
| 第二轮 | 卖家密码修改与旧会话撤销（原联系信息修改、手动冻结解冻已于V6.0退役）。 |
| 第三轮 | 多商品、两级分类、库存与售罄自动下架、搜索与热点、多图富文本、客户注册登录、卖家客户管理。 |
| 第四轮 | 购物车、收藏、购物车转收藏、批量勾选结算、订单推进与取消、在线定制、匠人主页及制作时间轴。 |
| 第五轮 | 模拟支付方式与收银台、多收货地址管理、物流发货与查询、售后申请与卖家售后管理。 |
| 第六轮（功能退役） | 退役第一至五轮遗留的购买意向、口令码、FIFO队列、手动冻结、交易冻结与交易地点，收敛商品状态为在售/已下架。 |

## 开发启动

需要Java17+、Maven3.6.3+、Node22+。后端目录`project/mvp-v1.0/backend`执行`mvn spring-boot:run`；前端目录`project/mvp-v1.0/frontend`执行`npm ci`、`npm run dev`。打开`http://localhost:5173`。

| 入口 | 路径 |
| --- | --- |
| 商品浏览与详情 | `/` |
| 在线定制专区 | `/customization` |
| 客户注册 | `/customer/register` |
| 客户登录 | `/customer/login` |
| 个人中心 | `/customer/account` |
| 收货地址管理 | `/customer/addresses` |
| 购物车、收藏夹 | `/customer/cart`、`/customer/favorites` |
| 结算确认与收银台 | `/customer/checkout`、`/customer/shop-orders/:id/pay` |
| 我的订单与售后 | `/customer/shop-orders`、`/customer/shop-orders/:id/after-sales` |
| 卖家登录 | `/seller/login` |
| 商品、分类、库存、客户及账号管理 | `/seller/dashboard` |
| 卖家订单与发货管理 | `/seller/shop-orders` |
| 卖家售后管理 | `/seller/after-sales` |

初始卖家`admin/123456`仅首次建库使用，改密后不会因重启恢复初始密码。日常H2数据库及上传目录在启动目录`data`中。

## 文档和成果物

| 成果物 | 链接 |
| --- | --- |
| 需求规格 | [完整需求](requirement/第1轮/在线购物系统需求规格说明书.md) |
| 第三轮需求补充 | [第三轮需求](requirement/第3轮/第三轮需求补充说明.md) |
| 第五轮需求补充 | [第五轮需求](requirement/第5轮/第五轮需求补充说明.md) |
| 第六轮功能退役清单 | [功能退役清单](requirement/第6轮/功能退役清单.md) |
| 第三轮功能说明 | [功能说明](project/mvp-v1.0/第三轮功能说明.md) |
| 子系统划分 | [子系统说明](subsystem/在线购物系统子系统划分说明.md) |
| 后端接口 | [接口说明](project/mvp-v1.0/backend/后端接口说明.md) |
| 数据模型 | [字段与关系](project/mvp-v1.0/backend/docs/数据模型图.md) |
| 三轮测试方案 | [测试总方案](tests/三轮测试总方案.md) |
| 首轮测试 | [首轮用例](tests/在线购物系统首轮验收测试用例.md) |
| 第二轮测试 | [第二轮用例](tests/在线购物系统第二轮验收测试用例.md) |
| 第三轮测试 | [第三轮用例](tests/在线购物系统第三轮验收测试用例.md) |
| 第四轮测试 | [第四轮测试说明](tests/第四轮测试说明.md) |
| 第五轮测试 | [第五轮测试说明](tests/第五轮测试说明.md) |

## 测试运行

运行`tests/run-tests.cmd`执行全部有效回归与验收测试；也可运行`tests/run-iteration1-tests.cmd`、`run-iteration2-tests.cmd`、`run-iteration3-tests.cmd`、`run-iteration4-tests.cmd`分轮运行。随V6.0功能退役停用的历史用例均已在测试文档中标注停用状态并可追溯。

功能测试为网页人工验收，待执行状态单独保留；接口自动化使用独立内存H2与`target`测试上传目录，不操作日常`data`。

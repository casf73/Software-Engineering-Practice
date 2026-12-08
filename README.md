# 在线购物系统

Vue3与Element Plus前端，Spring Boot与H2后端。当前 V6.0 完成功能退役，保留挑战 C 的购物车、定制、支付、配送与售后，源码沿用project/mvp-v1.0。

## 迭代功能

| 轮次 | 验收内容 |
| --- | --- |
| 当前 V6.0 | 访客浏览商品；客户注册登录；购物车与结算；支付、配送、售后与在线定制。 |
| 首轮（历史） | 基础商品及上传；旧购买意向、口令码、FIFO 已退役。 |
| 第二轮（历史） | 卖家密码修改保留；旧联系信息修改、手动冻结解冻已退役。 |
| 第三轮 | 多商品、两级分类、库存与售罄下架、搜索、多图富文本、客户注册登录和历史、卖家客户管理。 |
| 第四轮 | 购物车、收藏、批量勾选结算、订单推进与取消、在线定制、匠人主页及制作时间轴。 |

## 开发启动

需要Java17+、Maven3.6.3+、Node22+。后端目录project/mvp-v1.0/backend执行mvn spring-boot:run；前端目录project/mvp-v1.0/frontend执行npm ci、npm run dev。打开http://localhost:5173。

| 入口 | 路径 |
| --- | --- |
| 商品浏览 | / |
| 客户注册 | /customer/register |
| 客户登录 | /customer/login |
| 个人资料 | /customer/account |
| 购物车、收藏夹 | /customer/cart、/customer/favorites |
| 我的订单 | /customer/shop-orders |
| 卖家订单管理 | /seller/shop-orders |
| 卖家登录 | /seller/login |
| 商品、分类、库存、客户及账号管理 | /seller/dashboard |

初始卖家admin/123456仅首次建库使用，改密后不会因重启恢复初始密码。日常H2数据库及上传目录在启动目录data中。

## 文档和成果物

| 成果物 | 链接 |
| --- | --- |
| 需求规格 | [V6.0 当前说明](requirement/第6轮/V6.0功能退役说明.md) |
| 第三轮需求补充 | [第三轮需求](requirement/第3轮/第三轮需求补充说明.md) |
| 第三轮功能说明 | [功能说明](project/mvp-v1.0/第三轮功能说明.md) |
| 子系统划分 | [子系统说明](subsystem/在线购物系统子系统划分说明.md) |
| 后端接口 | [接口说明](project/mvp-v1.0/backend/后端接口说明.md) |
| 数据模型 | [字段与关系](project/mvp-v1.0/backend/docs/数据模型图.md) |
| 三轮测试方案 | [测试总方案](tests/三轮测试总方案.md) |
| 首轮测试 | [首轮用例](tests/在线购物系统首轮验收测试用例.md) |
| 第二轮测试 | [第二轮用例](tests/在线购物系统第二轮验收测试用例.md) |
| 第三轮测试 | [第三轮用例](tests/在线购物系统第三轮验收测试用例.md) |
| 第四轮测试 | [第四轮测试说明](tests/第四轮测试说明.md) |

## 测试运行

运行tests/run-tests.cmd执行全部接口回归和已有基础补充测试；也可运行tests/run-iteration1-tests.cmd、run-iteration2-tests.cmd、run-iteration3-tests.cmd、run-iteration4-tests.cmd分轮运行。

每轮实例目录下先分功能测试和接口测试，再按总用例编号及第n个测试实例划分。每总用例每类至少8个实例；Excel中分别展示总方案、功能测试、接口测试、原始请求数据，末行解释测试设计方法。

功能测试为网页人工验收，待执行状态单独保留；接口自动化使用独立内存H2与target测试上传目录，不操作日常data。第四轮通过源码启动，验收测试走独立内存 H2。

## V6.0 功能退役

[退役清单与迁移说明](requirement/第6轮/V6.0功能退役说明.md) · [当前产品原型](requirement/第6轮/产品原型/index.html) · [删减后回归范围](tests/第六轮功能退役/删减后回归范围.md)。第一至五轮需求和原型保留为历史资料，不作为当前功能入口。

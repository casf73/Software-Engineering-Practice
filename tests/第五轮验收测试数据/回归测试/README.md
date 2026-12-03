# 回归测试

本目录存放前四轮跨轮交叉点的回归数据，当前补全功能测试，共 28 例，编号 RG-01～RG-28。

## 目录结构

```
回归测试/
└── 功能测试/
    └── RG-01～RG-28/
        └── 第1个测试实例/
            ├── instance.json
            └── 操作步骤.md
```

`instance.json` 保存用例编号、分组、覆盖需求、测试方法和操作/预期；`操作步骤.md` 提供可直接照做的浏览器人工步骤。

## 范围说明

本次只补全功能测试 28 例。跨轮接口断言由下文的自动化测试类覆盖，未在“单接口测试”“综合接口测试”目录重复生成 fixture。

## 用例依据

- [在线购物系统前四轮回归测试用例](../../在线购物系统前四轮回归测试用例.md)
- [前四轮回归测试用例数据清单](../../前四轮回归测试用例数据清单.xlsx)

## 执行方式

1. 按基线准备卖家 `admin/123456`、客户甲 `regbuyer01`、客户乙 `regbuyer02`。
2. 按实例中的前置数据准备商品、库存、分类、地址和意向。
3. 在浏览器逐条执行，实际结果另行登记；每条用例前恢复基线，避免订单和库存跨用例复用。

接口级回归由 `project/mvp-v1.0/backend/src/test/java/cn/codelyy/store/IterationRegressionIntegrationTest.java` 自动执行：

```powershell
cd project/mvp-v1.0/backend
mvn -Dtest=IterationRegressionIntegrationTest test
```

页面文案、缩略图布局等展示类断言以功能实例中的人工步骤为准；接口自动化验证对应的状态、库存、权限和快照字段。

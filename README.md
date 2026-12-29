# 高校学生活动管理系统的设计与实现

**v45 · 统一审批工作流与数据库深度优化**

系统面向高校活动负责人、校院系管理员、财务人员和学生。负责人在 Web 管理端一次提交活动方案和初始预算，行政与财务人员分别审批。所有必要审批通过后，系统生成待发布活动，由负责人确认发布。学生通过微信小程序报名、扫码签到和评价。活动结束后，负责人提交成果，验收通过后可申请报销。

## 从立项到归档

活动档案按七个阶段组织。① 活动立项申请 → ② 立项与经费审批 → ③ 活动发布与筹备 → ④ 活动开展 → ⑤ 总结与成果验收 → ⑥ 经费报销与结算 → ⑦ 综合归档。

| 使用场景 | 主要功能 |
| --- | --- |
| 组织与权限 | 学校、学院、系三级组织及职能部门。平台、组织、负责人和财务人员使用独立工作空间，统一管理角色授权、动态功能权限、组织数据范围及授权历史 |
| 立项与筹备 | AI 活动策划、方案编辑、预算明细、行政与财务并行审批、公共场地预约及冲突检测、筹备清单和重大变更重新审批 |
| 学生参与 | 个性化活动推荐、课表冲突检查、专业及技能等报名资格、自愿报名与指定范围强制参与、活动变更通知及确认知悉 |
| 现场管理 | 动态二维码大屏、单次签到或签到签退、实时统计、手动补签及撤销记录。双签模式下完成签到和签退才计入有效参与 |
| 成果与财务 | 总结版本、退回补充、成果验收、预算调整、事前拨付、采购预占、发票、报销、核销与结算。无经费活动跳过财务环节 |
| 分析与移动端 | AI 评价反馈分析、活动质量分析和学生成长画像。微信小程序提供学生参与功能及负责人报名、签到管理入口 |

## 数据库版本

v38 至 v45 从 88 张表精简至 **76 张表、754 个字段、160 个外键、311 个索引（含主键）、62 个 CHECK 约束、16 个视图**。角色主数据、用户授权关系及授权历史已统一。

- **v43** 通过课表导入批次确定学生归属，数据库按数量与单价计算预算行金额，财务独立核定批准金额。
- **v44** 将四类报名资格整合到 `activity_requirement`，立项与正式活动共用 `participation_scope`，文件访问地址由元数据派生。
- **v45** 将八张审批表整合为五张工作流表。审批资格、业务生效和预算控制仍由对应业务服务校验。重大变更、成果验收及历史普通活动审核保留独立记录。

| 工作流表 | 职责 |
| --- | --- |
| `workflow_rule` | 区分行政与财务规则，按组织、活动类型、金额及优先级匹配 |
| `workflow_instance` | 关联业务对象及版本，冻结规则快照，记录当前步骤和状态 |
| `workflow_node` | 保存有序路线、审批组织、办理资格类型及节点状态 |
| `workflow_record` | 保存办理人、操作、意见、时间及历史来源 |
| `workflow_fund_detail` | 按经费版本保留调整前后金额、财务核定金额及申请快照，供拨付关联 |

## 安装与升级

后端采用 JDK 17、Spring Boot、MyBatis，依赖 MySQL 8.0.22 和 Redis。管理端采用 Vue 3、Element Plus 和 Vite，AI 服务采用 FastAPI。以下命令从仓库根目录执行，数据库重定向示例适用于 CMD 或 Bash。

### 全新安装

启动 MySQL 和 Redis，准备 Maven、Node.js、npm 及 Python 3.9+。通过本机环境设置 `DB_USERNAME`、`DB_PASSWORD` 和 `JWT_SECRET`，已有环境沿用原值。数据库工具未获取口令时会交互询问。参考[后端配置模板](backend/src/main/resources/application-local.yml.example)和[数据库基线](db/baseline.json)。

```bash
python -m pip install "PyMySQL[rsa]"
mvn -f backend/pom.xml -DskipTests package
mysql -u root -p -e "CREATE DATABASE activity_manage CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci"
mysql --default-character-set=utf8mb4 -u root -p activity_manage < db/schema.sql
mysql --default-character-set=utf8mb4 -u root -p activity_manage < db/init_data.sql
python db/tools/check_schema_consistency.py activity_manage
python db/tools/bootstrap.py --database activity_manage --username platform_admin
```

仅对无账号的新库初始化管理员，首次登录须改密。新库无需重放迁移脚本。

### 已有数据库升级

先暂停写入及定时任务，完整备份并恢复到隔离库。先用隔离库名演练以下适用步骤，核验后再升级原库。已有 v45 库只需核对基线。不要重跑初始化脚本或使用 MySQL 的 `--force`。

```bash
# 仅 v42 起步时执行
python db/migration_v43_database_optimization.py activity_manage
python db/migration_v43_database_optimization.py activity_manage --apply

# 仅 v43 升至 v44
mysql --default-character-set=utf8mb4 -u root -p activity_manage < db/migration_v44_database_refactor.sql

# v44 升至 v45，先预检，再通过 Python 入口分段执行 SQL
python db/migration_v45.py activity_manage
python db/migration_v45.py activity_manage --apply
python db/tools/check_schema_consistency.py activity_manage
```

DDL 中断时保持停写，按基线中的恢复指引将已验证备份恢复到独立空库，核验后切回对应版本后端。不要直接覆盖原库。

### 启动服务

分别在独立终端运行以下命令。后端默认使用本机 MySQL 的 IPv6 回环地址，仅支持 IPv4 时通过 `SPRING_DATASOURCE_URL` 指定实际 JDBC 地址。

```bash
cd backend
java -jar target/activity-manage-backend-1.0.0.jar
```

```bash
cd admin
npm ci
npm run dev
```

管理端默认访问 http://localhost:5173，开发代理指向后端 8081。生产构建执行 `npm run build`。按 [AI 服务说明](ai-service/README.md)安装依赖并配置本地环境，在 `ai-service` 目录运行 `python -m uvicorn app.main:app --host 127.0.0.1 --port 8001`。

微信开发者工具导入 `miniprogram` 前，将 `config/dev-address.example.js` 复制为同目录的 `dev-address.js`。真机调试使用手机可访问的局域网地址，保留现有本机配置。

## 验证范围

v45 已验证备份恢复、升级及重复执行、新装结构一致性、双线审批与并发、场地冲突回滚、采购报销及专项授权，并抽查八类账号登录和业务查询。未执行全量业务回归。

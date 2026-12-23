# 高校监考安排管理系统

面向高校教务场景的监考安排课程设计项目。采用 **Spring Boot 3 + MyBatis-Plus + MySQL 8 + Vue 3 + Element Plus + Vite**，实现教师、教室、考试批次、考试场次、请假和监考安排的完整管理，并重点实现自动排考、约束冲突检测、主考递补和实时异常状态。

系统为 **单管理员模式**：不提供登录注册、角色权限、教师账号或教师个人中心。

## 课程设计文档

- [课程设计报告（Word 可编辑版）](高校监考安排管理系统课程设计报告.docx)
- [课程设计报告（PDF 预览版）](高校监考安排管理系统课程设计报告.pdf)

## 界面预览

![监考安排主页](screenshots/01-arrangements.png)

![监考详情](screenshots/02-arrangement-detail.png)

![学校教室数据](screenshots/06-classrooms-school-data.png)

![修改考试信息时的冲突提示](screenshots/05-exam-update-conflict.png)

## 一、功能概览

| 模块 | 已实现功能 |
| --- | --- |
| 教师管理 | 分页、姓名/院系搜索、新增、编辑、删除影响预览与确认；删除时有监考安排需二次确认，连带清理监考记录和请假记录，并重新计算主考 |
| 教室管理 | 分页、名称/编号/楼号/使用部门关键字搜索，可按场地类别、楼号、可借用、可排课筛选；教室详情；新增、编辑、删除；容量和默认监考人数必须大于 0；被考试场次引用的教室禁止删除；已导入学校场地表的 652 间教室 |
| 考试批次管理 | 列表、新建、编辑、删除、查看详情、一键生成指定数量待编辑场次；生成防重复；日期范围校验；删除批次保留考试并解除关联 |
| 考试场次管理 | 按批次、日期、科目筛选；新增、编辑、删除；教室默认监考人数自动带出；修改时间/教室/批次时重新校验全部已安排教师并阻止冲突保存 |
| 教师请假管理 | 按教师筛选；新增、编辑、删除；严格区间重叠检测；保存前影响预览、保存后影响提示；保留原监考并标记待调整；查看影响场次 |
| 监考安排管理 | 考试安排主页（统计卡片、筛选、分页、状态标签）；自动排考；手动添加/删除监考人员；清空安排二次确认；监考详情；主考自动递补；可用/不可用教师及原因 |
| 异常状态 | 请假冲突、时间冲突、同批次同教室重复、未安排、安排中、已排满、存在异常、超额安排；异常状态实时计算，不落库 |

页面采用教务管理后台风格：深蓝侧栏、白色内容面板、紧凑表格和克制的 Element Plus 组件，无登录页和复杂数据可视化。

## 二、技术栈

- 后端：Java 17、Spring Boot 3.3.5、MyBatis-Plus 3.5.7、MySQL 8、Maven
- 前端：Vue 3、Vue Router、Element Plus、Axios、Vite
- 接口：RESTful JSON API，统一前缀 `/api`
- 数据库：6 张核心表 `teacher`、`classroom`、`exam_round`、`exam`、`teacher_leave`、`invigilator`

## 三、目录结构

```text
.
├── backend/                         Spring Boot 后端
│   ├── pom.xml
│   └── src/
│       ├── main/java/...            controller / service / mapper / entity / dto
│       ├── main/resources/
│       │   ├── application.yml
│       │   └── db/
│       │       ├── schema.sql
│       │       └── classrooms-school.json   652 间学校教室初始化数据
│       └── test/java/...            JUnit 业务规则单元测试
├── frontend/                        Vue 3 + Vite 前端
│   ├── package.json
│   ├── vite.config.js
│   ├── public/favicon.svg
│   └── src/
│       ├── api/                     Axios 接口封装
│       ├── layout/AdminLayout.vue   教务风格后台布局
│       ├── views/                   六个业务模块页面
│       ├── components/StatusTag.vue
│       ├── router/index.js
│       └── styles/main.css
├── database/
│   └── invigilation_db.sql          含 6 张表与演示数据的完整初始化脚本
├── scripts/
│   ├── build-all.sh                 前端构建 + 后端测试/打包
│   ├── import-classrooms.py         学校场地表 xlsx -> 初始化 JSON 转换脚本
│   └── api-e2e.py                   88 项 API 业务规则回归脚本
├── screenshots/                     页面截图
├── 文件1797955673329.xlsx            用户提供的学校场地原始表（保持原样）
├── .env.example
└── README.md
```

## 四、快速开始

### 环境要求

- JDK 17 或更高版本（本项目在 JDK 21 上编译，`pom.xml` 目标字节码为 Java 17）
- Maven 3.9+
- MySQL 8.0+
- Node.js 18+ 与 npm

### 1. 数据库准备

方式一（推荐）：MySQL 可用且账号有建库权限时，启动后端会自动执行建表并初始化演示数据。首次启动时 `teacher` 表为空，`DataInitializer` 会写入 20 名教师、学校场地表中的 652 间教室、1 个批次、2 场考试、2 条请假记录。

> 如果此前已经用旧版 5 间演示教室初始化过数据库，`DataInitializer` 不会重复执行。升级学校教室数据需要先备份，再按方式二重新导入完整初始化脚本（或自行迁移历史数据）。

方式二：手动导入完整初始化脚本。脚本包含建库、6 张表与演示数据，**需要目标 `invigilation_db` 为空库或不存在**；如已有数据请先备份并自行重建：

```bash
mysql -uroot -p -e "DROP DATABASE IF EXISTS invigilation_db;"
mysql -uroot -p < database/invigilation_db.sql
```

连接参数通过环境变量配置，也可修改 `backend/src/main/resources/application.yml`：

```bash
export DB_URL='jdbc:mysql://127.0.0.1:3306/invigilation_db?createDatabaseIfNotExist=true&useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true&rewriteBatchedStatements=true'
export DB_USERNAME=root
export DB_PASSWORD='你的密码'
export SERVER_PORT=8088
```

### 2. 后端启动

```bash
cd backend
mvn spring-boot:run
```

默认端口 `8088`，启动日志出现“演示数据初始化完成”即表示首次初始化成功。
后端 API 根地址：`http://127.0.0.1:8088/api`。

### 3. 前端开发启动

```bash
cd frontend
npm install
npm run dev
```

访问：`http://127.0.0.1:5173/#/arrangements`。
Vite 会把 `/api` 代理到 `http://127.0.0.1:8088`；后端端口不同时设置 `VITE_API_TARGET`。

### 4. 单端口部署（前端构建进后端 jar）

```bash
./scripts/build-all.sh
DB_URL='...' DB_USERNAME=root DB_PASSWORD='...' \
  java -jar backend/target/invigilation-system-1.0.0.jar
```

访问：`http://127.0.0.1:8088/#/arrangements`。前端使用 hash 路由，无需额外配置 SPA fallback。

## 五、演示数据

| 数据 | 数量 | 示例 |
| --- | --- | --- |
| 教师 | 20 名 | 张伟、王芳、李强……覆盖计算机、外国语、数学、物理等院系 |
| 教室 | 652 间 | 来自学校场地表；含 1206（场地编号 00222，普通教室，60 座/考试 30 座，默认 2 人）、1101（00007，媒体教室，130 座/考试 60 座，默认 2 人）等 |
| 考试批次 | 1 个 | 12月英语四六级考试，2026-12-12 至 2026-12-12，考试次数 2 |
| 考试场次 | 2 场 | 大学英语四级 09:00–11:00 教室 1206（00222）；大学英语六级 15:00–17:00 教室 1101（00007）；均需 2 人 |
| 请假记录 | 2 条 | 张伟 08:30–10:00（参加教学研讨会）；王芳 14:00–18:00（因病请假） |
| 监考安排 | 初始 0 条 | 由管理员自动排考或手动添加 |

首次启动的 2 场考试均处于“未安排”状态。可直接在“监考安排”页点击“自动安排”：大学英语四级将优先安排王芳、李强（张伟因请假被过滤）；大学英语六级将安排张伟、刘洋（王芳因请假被过滤，且遵循当前批次次数均衡）。

### 学校教室数据导入说明

数据来源为用户提供的 `文件1797955673329.xlsx`（工作表 `sheet1`，共 652 行场地，原始文件保持不变）。已全部导入并通过唯一场地编号区分。

| 原表列 | 项目字段 | 说明 |
| --- | --- | --- |
| 场地编号 | `code` | 全表唯一，保留原始前导零，如 `00222` |
| 场地名称 | `name` | 原表有 631 个不同名称、21 组重名；重名场地在界面用编号/楼号/类别区分 |
| 校区、场地类别、楼号、楼层号 | `campus`、`roomType`、`building`、`floorNo` | 直接导入，空值保持为空 |
| 座位数、考试座位数 | `seatCount`、`examSeatCount` | 原始数值单独保留，空值保持为空 |
| 座位数 / 考试座位数（派生） | `capacity`（教室容量） | 优先取座位数；座位数缺失或为 0 时用考试座位数补齐；仍无法确定时为 `NULL`，页面显示“待补充” |
| 是否可借用、是否可排课 | `borrowable`、`schedulable` | 仅作信息展示与筛选，不作为排考的硬性限制（学校“可借用”口径不等同于教务处考试安排权限） |
| 使用部门、托管部门、场地二级类别、场地备注信息 | `usingDepartment`、`ownerDepartment`、`secondaryType`、`remark` | 直接导入；使用部门保留原表逗号分隔文本 |
| 场地借用类型、场地管理员、使用班级、建筑面积 | 未导入 | 原表这 4 列全部为空，不增加无意义的列 |

补充说明：

- **默认监考人数**：原表没有该字段，导入时统一设为 **2 人**；可在“教室管理”中按学校要求逐间调整。
- **容量待补充**：640 间可确定容量；12 间源表中座位数与考试座位数均为空或为 0（如 `2308`、`E651`、`9考场人工智能产业学院考试中心` 等），`capacity` 留空并在界面醒目标记，编辑时必须补全后才能保存。
- **重名**：例如 `1203` 同时存在“媒体教室”和“画室”，`2305` 同时存在“普通教室”和“画室”；种子考试已按编号映射，新增考试选教室时下拉框也会显示编号、楼号与类别。
- **重新生成初始化数据**：若学校场地表更新，执行 `python3 scripts/import-classrooms.py 新表.xlsx`（依赖 `openpyxl`）重新生成 `backend/src/main/resources/db/classrooms-school.json`，再重建空库并重启后端。
- **同步到已有数据库**：可重新导入 `database/invigilation_db.sql`（会重建演示库，请先备份）。`DataInitializer` 只在 `teacher` 表为空时执行，不会自动覆盖已有数据库。

## 六、核心业务规则实现说明

### 1. 时间区间与冲突

- 统一按严格不等式判断：`A.start < B.end 且 A.end > B.start` 才算时间重叠。
- 请假与考试重叠：`请假开始 < 考试结束 且 请假结束 > 考试开始`。
- 因此 `09:00–11:00` 与 `11:00–13:00` **不冲突**；请假在 `11:00` 结束也不影响 `09:00–11:00` 的考试。
- 前端 Element Plus 时间控件统一使用 `HH:mm:ss`，日期使用 `YYYY-MM-DD`；后端用 `LocalDate` / `LocalTime` / `LocalDateTime` 处理。

### 2. 自动排考

1. 先检查考试是否存在、信息是否完整、是否已排满或超额；已排满直接返回“本场已排满”，不做任何操作。
2. 过滤已有本场安排、请假冲突、时间冲突、同批次同教室重复的教师。
3. 候选教师按“监考次数升序 + 教师 ID 升序”排序：
   - 有所属批次：统计该教师在当前批次全部考试的监考场次数；
   - 无所属批次：统计该教师全部考试的监考场次数。
4. 只补充 `need_count - 已安排人数` 名教师；保留已有安排和已有主考；没有主考时新安排的第一名教师设为主考。
5. 候选不足时 **本次不写入任何自动排考结果**，返回“可用教师不足，还差 N 人”。N 为按当前候选人数仍无法补足的人数。
6. 自动排考、手动添加、删除、清空、考试修改、请假、教师/教室/批次删除等写操作均在事务中执行，并先锁定教师集合，避免并发导致的冲突漏检。

> 关于文档第十二节“是否允许部分成功”的未确认建议，本项目按最终业务规则总表 R09 和 3.4 节第 11 步执行：**不足时不部分写入**。这样管理员看到的缺口与最终写入保持一致，不会出现隐藏的部分成功。

### 3. 主考与副考

- 每场最多一名主考；主考用 `invigilator.is_chief = 1`，副考为 `0`。
- 第一位被安排的教师自动成为主考。
- 删除主考后，按 `invigilator.id` 升序的剩余第一位教师自动递补；删除副考不影响主考；删空后无主考。
- 自动补排已有主考时不重新指定主考；若历史数据中本场无主考，则第一名新补排教师成为主考。

### 4. 实时异常状态

状态不保存在监考记录中，每次查询根据当前考试、请假和监考关系实时计算：

| 状态 | 判断条件（按优先级） |
| --- | --- |
| 待编辑 | 批次生成的场次尚未填写完整考试信息 |
| 存在异常 | 存在请假冲突、时间冲突或同批次同教室重复 |
| 超额安排 | 无约束冲突，但已安排人数 > 需监考人数 |
| 已排满 | 已安排人数 = 需监考人数，且无约束冲突 |
| 安排中 | 0 < 已安排人数 < 需监考人数，且无约束冲突 |
| 未安排 | 已安排人数 = 0，且无约束冲突 |

顶部统计：`未排满场次` 统计信息完整且已安排人数小于需求人数的场次（含存在异常但人数不足的场次）；`异常场次` 统计存在约束冲突或超额安排的场次，可能与未排满场次重叠。`待编辑` 单独记录在统计返回值中，不计入已排满或异常。

### 5. 请假与已有监考冲突

- 按文档第十二节建议 A 与正文规则：新增/修改请假时允许保存，**不自动删除或替换原有监考人员**。
- 保存后返回影响场次数量、已有监考冲突数量与场次列表；页面提示“待调整”，相关考试立即显示“存在异常”。
- 请假修改或删除后，所有考试异常状态由实时计算自动恢复/更新。

### 6. 修改考试时间、教室或批次

- 当考试日期、开始时间、结束时间、教室或所属批次发生变化时，对当前已安排的全部教师重新校验请假、时间冲突、同批次同教室重复；任何一名教师不满足条件即返回 409 并拒绝对话框保存，同时给出教师姓名、冲突类型和详细信息。
- 只修改科目、班级、需监考人数等非时间/教室/批次字段时，不会被已有异常阻断。
- 所属批次日期范围对考试日期形成硬约束；修改批次日期范围时，若已有已填日期的关联考试超出新范围，也会拒绝并提示具体场次。

### 7. 删除语义

| 删除对象 | 行为 |
| --- | --- |
| 考试 | 级联删除该场监考安排；DB 外键 `ON DELETE CASCADE` 兜底 |
| 教师 | 先提示影响；存在监考安排时接口必须带 `confirmAssignments=true` 才执行；清理监考与请假，重新递补主考 |
| 批次 | 保留考试，`round_id` 置空；已有监考安排不变；批次重复冲突随之实时消失 |
| 教室 | 被考试场次引用时禁止删除 |
| 请假 | 只删除请假本身，原监考保留，异常状态实时恢复 |

### 8. 批次一键生成

- 生成的空白场次只设置 `round_id`，其余考试字段为空，状态为“待编辑”。
- 同一批次只要已有任意关联考试，就拒绝再次生成，避免重复点击导致重复数据；生成操作在事务中执行，配合前端按钮 loading 状态。
- 批次删除后，原先生成的考试场次保留并变为“未关联批次”。

### 9. 并发、事务与数据库约束

- 业务写操作使用 `@Transactional`；自动排考、添加/删除监考、清空、考试修改、请假、教师/教室/批次写操作通过锁定 `teacher` 行集合串行化，保证候选筛选和写入的一致性。
- `UNIQUE(exam_id, teacher_id)` 防止同一教师在同一场考试重复出现。
- 其余外键：考试-教室 `RESTRICT`、考试-批次 `SET NULL`、监考-考试 `CASCADE`、请假-教师 `CASCADE`、监考-教师 `RESTRICT`（由业务确认后先清理）。
- 数据库层另有 `CHECK` 约束保证容量/人数大于 0、结束时间晚于开始时间、批次开始日期不晚于结束日期。

### 10. R01–R20 对照

| 编号 | 落实位置 |
| --- | --- |
| R01 请假冲突不允许安排 | `ScheduleEvaluator.findBlockers` + `ArrangementService` 自动/手动校验 |
| R02 时间冲突不允许重复 | `ScheduleEvaluator.timeOverlaps`，严格不等式 |
| R03 同批次同教室不重复 | `ScheduleEvaluator.isSameRoundAndClassroom` |
| R04–R06 均衡排序 | `ArrangementService.autoArrange` 的候选排序，批次计数/全量计数 + 教师 ID 次级排序 |
| R07 自动排考保留已有只补缺口 | `ArrangementService.autoArrange` 计算 `lack`，只插入缺口人数 |
| R08 已排满不再排 | 自动排考返回 `ALREADY_FULL`，不写库；详情页禁用自动排考按钮，主页再次点击会收到“本场已排满”提示 |
| R09 不足提示缺额 | 返回 `INSUFFICIENT_TEACHERS` 与 `shortageCount`，本场不写入 |
| R10 手动添加后端复检 | `ArrangementService.addInvigilator` 重新执行全部约束与上限检查 |
| R11 删除主考自动递补 | `ChiefService.normalizeChief`，按安排记录 ID 升序 |
| R12 请假保存保留原监考并标记待调整 | `LeaveService` + `ScheduleQueryService` 实时状态与提示 |
| R13 修改考试校验既有监考 | `ExamService.update` 对 time/date/classroom/round 变化重校验 |
| R14 删除考试级联监考 | `ExamService.delete` + 外键 CASCADE |
| R15 删除教师确认清理 | `TeacherService.deleteImpact/delete`，`confirmAssignments` 保护 |
| R16 删除批次保留考试 | `RoundService.delete`，`round_id` 置空 |
| R17 批次生成空白场次 | `RoundService.generate`，只填 `round_id` |
| R18 严格时间区间 | `ScheduleEvaluator`，`<` / `>` |
| R19 每场最多一名主考 | `ChiefService` + 排考/添加/删除流程 |
| R20 以考试 need_count 为准 | 所有人数判断使用 `exam.need_count`，教室默认值只用于新建时带出 |

## 七、接口一览

所有响应为 JSON；业务错误使用 4xx 状态码与如下结构：

```json
{
  "status": 409,
  "code": "EXAM_UPDATE_CONFLICT",
  "message": "无法保存考试信息：……",
  "details": [],
  "timestamp": "2026-12-23T00:00:00"
}
```

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/teachers` | 教师分页查询（`page,size,name,dept`） |
| GET | `/api/teachers/options` | 教师选项 |
| GET | `/api/teachers/{id}/delete-impact` | 教师删除影响预览 |
| POST / PUT / DELETE | `/api/teachers`、`/api/teachers/{id}` | 教师增改删（删除可带 `confirmAssignments=true`） |
| GET | `/api/classrooms`、`/api/classrooms/options` | 教室分页与选项；分页支持 `keyword,campus,roomType,building,borrowable,schedulable`，返回编号、校区、类别、座位/考试座位、借用/排课、使用部门等字段 |
| POST / PUT / DELETE | `/api/classrooms`、`/api/classrooms/{id}` | 教室增改删 |
| GET | `/api/rounds`、`/api/rounds/options`、`/api/rounds/{id}` | 批次分页、选项、详情（含关联场次） |
| POST | `/api/rounds`、`/api/rounds/{id}/generate` | 新建批次、一键生成场次 |
| PUT / DELETE | `/api/rounds/{id}` | 修改/删除批次 |
| GET | `/api/exams`、`/api/exams/{id}` | 考试分页查询（`roundId,examDate,subject`）、单场信息 |
| POST / PUT / DELETE | `/api/exams`、`/api/exams/{id}` | 考试增改删（PUT 冲突返回 409 + `details`） |
| GET | `/api/leaves`、`/api/leaves/{id}/impact`、`/api/leaves/preview` | 请假分页、影响详情、影响预览 |
| POST / PUT / DELETE | `/api/leaves`、`/api/leaves/{id}` | 请假增改删，返回影响统计与提示 |
| GET | `/api/arrangements` | 安排主页（`roundId,examDate,subject,status,page,size`），返回 `summary` |
| GET | `/api/arrangements/{examId}` | 监考详情：基本信息、已安排、可用/不可用教师、冲突、请假影响 |
| POST | `/api/arrangements/{examId}/auto-arrange` | 自动排考 |
| POST | `/api/arrangements/{examId}/invigilators` | 手动添加，body `{"teacherId": 1}` |
| DELETE | `/api/arrangements/{examId}/invigilators/{invigilatorId}` | 删除单名监考人员 |
| DELETE | `/api/arrangements/{examId}/invigilators` | 清空本场监考安排（前端二次确认） |

## 八、测试与验证

### 后端单元测试

```bash
cd backend
mvn test
```

`ScheduleEvaluatorTest` 覆盖 4 组纯业务断言：时间严格重叠、请假严格重叠、三类阻断原因、考试冲突明细；`ClassroomSeedDataTest` 校验 652 间学校教室初始化数据的编号唯一性、重名数量、容量待补充数量及借用/排课统计。

### API 业务规则回归

先确保数据库为 **全新演示数据**（见“数据库准备”），启动后端，然后运行：

```bash
API_BASE=http://127.0.0.1:8088/api python3 scripts/api-e2e.py
```

脚本覆盖 88 项断言：初始化数量（含 652 间学校教室）、学校教室字段与筛选、CRUD 校验、批次生成/防重复/日期范围、自动排考均衡、严格边界、手动添加复检、请假保留原监考、考试修改完整重校验、不足不写入、主考递补、超额安排、教师删除确认与清理、级联删除等。**脚本会修改数据，运行后请重新导入初始化脚本或重建演示库。**

### 已完成的界面验证

- 监考安排主页：统计卡片、筛选、自动安排、已排满提示、清空二次确认、进入详情。
- 监考详情：手动添加、满员提示、删除主考后自动递补、可用/不可用教师及原因、异常与影响分区。
- 考试管理：新增考试对话框（批次/日期/时间/教室联动、默认人数带出）、修改时间触发冲突详情弹窗且不落库。
- 批次管理：一键生成、详情抽屉、删除后保留考试并解除关联。
- 请假管理：新增请假、影响预览、保存后的待调整提示弹窗、查看影响抽屉。
- 教师管理：新增、必填校验、编辑、删除确认。
- 教室管理：学校场地表 652 间数据展示、关键字/场地类别/楼号/借用与排课筛选、详情抽屉、容量待补充提示、新增、必填校验、编辑、删除确认。

## 九、设计取舍与边界

- **文档内部不一致的处理**：第十二节中“自动排考部分成功（B）”与最终规则 R09、3.4 节第 11 步相冲突，本项目按最终规则表执行“不部分写入”；请假冲突按 A 执行（保留原监考）；批次日期按 B 执行（硬约束）。
- **软删除**：未采用，按需求执行物理删除并保留必要关联清理语义。
- **权限**：按需求不实现登录、注册、角色与教师账号。
- **性能**：每次状态查询会加载考试、教师、请假、监考快照并在内存计算，适合课程设计规模；如数据量明显增大，可将状态计算下推 SQL 或增加缓存/只读模型。
- **日期范围**：演示批次按说明书示例使用 2026-12-12；如实际使用日期较远，请自行调整批次和考试日期。
- **异常状态定义**：“未排满/安排中”属于人数进度状态，不计入顶部“异常场次”；顶部异常统计约束冲突与超额安排。两者可重叠（例如 1/2 且存在请假冲突）。

## 十、版本

- 后端：`1.0.0`
- 前端：`1.0.0`
- 需求依据：《高校监考安排管理系统最终版业务需求说明书 V2.0》

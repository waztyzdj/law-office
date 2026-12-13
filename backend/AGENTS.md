# 后端 AI 编码规范

> 适用范围：本文件约束 `backend/` 下所有 Java + Spring Boot 代码。后续 AI 或开发者修改后端前，必须先阅读并遵守本文件。

本文件是后端范围内的终点规范。文中提到前端、SQL、文档或 README 时，仅在当前任务实际涉及对应内容时检查；不要因“同步更新”措辞递归阅读其他规范文件。

## 维护原则

- 本规范是后端主规范，后续后端编码约定统一维护在此文件。
- 先读项目现有实现，再写新代码。优先复用 `framework`、`system`、`BaseController`、`BaseServiceImpl`、`BaseResult`、`QueryWrapperBuilderUtils`、`RequestContextUtils` 等既有能力。
- 当前技术基线参考 `pom.xml`：Java 17、Spring Boot 3.2.5、Spring Framework 6、Jakarta Servlet/Validation、MyBatis-Plus 3.5.x、Shiro 2、JWT、Redis、MinIO、EasyExcel。
- 官方实践参考：
  - Spring Boot Reference: https://docs.spring.io/spring-boot/index.html
  - Spring Framework Validation: https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-controller/ann-validation.html
  - Spring Framework Exceptions: https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-controller/ann-exceptionhandler.html
  - Spring Boot Testing: https://docs.spring.io/spring-boot/reference/testing/

## AI 工作流

1. 修改前先用 `rg` / `rg --files` 查找同类 Controller、Service、Entity、Req、VO、Mapper 实现。
2. 优先做最小范围修改。不要重写框架基类、认证链路、租户链路或全局配置，除非任务明确要求。
3. 涉及接口时同步检查：请求校验、权限、租户隔离、审计字段、异常响应、日志、前端协议兼容性。
4. 涉及数据库时同步检查：逻辑删除、唯一性、索引、事务、批量性能、数据迁移 SQL。
5. 涉及安全时同步检查：密码、token、权限码、租户 ID、文件路径、日志脱敏。
6. 完成后至少运行 Maven 编译；影响核心框架、认证、权限、SQL 或公共工具时补充相关测试或人工验证说明。
7. 如果发现稳定的新项目约定，及时补充到本文件。

## 目录边界

- `com.lawoffice.framework`：通用框架层。放 BaseController/BaseService、统一返回、异常处理、租户、日志、查询构建、通用 DTO/Req/VO。禁止依赖具体业务模块。
- `com.lawoffice.system`：系统管理域。包含用户、角色、菜单、权限、字典、部门、租户、文件、认证等。
- `com.lawoffice.case`、`home`、`oa`：业务域。新业务按领域建包，保持 `controller/entity/mapper/req/service/vo` 结构。
- `com.lawoffice.workflow`：工作流与审批能力域。承载 Flowable 集成、流程模型、表单实例、任务和审批记录等横向能力，避免绑定到单一 OA 模块。
- `com.lawoffice.util`：跨模块工具。工具类必须无状态、线程安全；有业务语义的逻辑优先放 Service。
- `src/main/resources`：配置和资源。环境差异放 `application-dev.yml`、`application-prod.yml`，禁止提交真实密钥。
- `sql/`：建表、初始化权限、菜单、字典等 SQL。后端字段或权限变更涉及数据库时必须同步。

## 分层规则

- Controller 只处理 HTTP 协议、参数接收、权限注解、结果包装，不写复杂业务逻辑。
- Service 承载业务规则、事务边界、校验、数据组装、跨 Mapper 协作。
- Mapper 只做数据库访问。复杂 SQL 可以放 Mapper XML 或注解，但必须可读、可解释、可索引。
- Entity 映射数据库表，不直接作为复杂接口响应对象扩散到前端。
- Req 接收前端请求并承担入参校验；VO 返回前端展示数据；DTO 用于服务层内部上下文传递。
- 业务扩展优先重写 `BaseController` / `BaseServiceImpl` 的 `doBeforeXxx`、`doAfterXxx` 钩子，避免复制整套 CRUD。
- 工作流等复杂业务域必须区分“表级 CRUD Service”和“运行时能力 Service”：一张业务表对应一个基础 CRUD Service；抄送、催办、附件、分支、图谱、安全校验等能力各自沉淀为独立 Service，不得继续堆入单个 Runtime/Process 大 Service。

## 命名规范

- 包名全部小写，按业务域分层：`com.lawoffice.system.controller`。
- Controller 以 `Controller` 结尾；Service 接口沿用项目约定以 `I` 开头，实现以 `Impl` 结尾。
- Entity、Req、VO、DTO 使用 PascalCase：`User`、`UserReq`、`UserVO`。
- Mapper 以 `Mapper` 结尾，并继承 MyBatis-Plus `BaseMapper<E>`。
- 方法名表达业务动作：`assignRoles`、`getCurrentUserDetailInfo`、`validateUnique`。
- 常量使用 `private static final`，命名为 UPPER_SNAKE_CASE。魔法数字和状态码必须抽成常量或枚举。
- 跨方法、跨类或代表稳定业务取值的常量必须放在对应业务域的 `constant` 包中，例如 `com.lawoffice.system.constant`；Service 实现类中只允许保留局部实现细节常量，禁止把存储类型、状态码、范围枚举、权限取值、虚拟节点前缀等业务常量长期堆在业务类里。
- 权限码使用 `模块:动作`，如 `user:view`、`user:edit`，并与前端 `permissionCodes` 保持一致。
- 业务域接口前缀、权限码前缀必须与当前业务包语义一致；例如工作流域使用 `/workflow` 和 `workflow:*`，不得继续使用旧的 `/workflow/approval` 或 `approval:*` 残留命名。

## Spring Boot 与 Java

- 新代码使用 Java 17 能力，但保持团队可读性。局部变量类型清晰时可用 `var`，公共 API 不使用 `var`。
- 类成员顺序必须清晰稳定：常量/静态字段、实例字段、构造器、公共方法、受保护方法、私有方法；禁止把属性字段穿插放在方法之间。
- 使用 Spring Boot 3 / Spring 6 的 `jakarta.*` 包，不引入 `javax.*` 旧依赖。
- 依赖注入优先使用构造器注入；新代码避免字段注入。必需依赖尽量声明为 `final`。
- 配置类使用 `@ConfigurationProperties` 绑定结构化配置；不要散落读取环境变量或硬编码配置值。
- Bean 命名和条件装配要明确。全局 Bean 修改前必须检查现有调用方。
- 只在事务边界方法上使用 `@Transactional(rollbackFor = Exception.class)`；只读查询可使用 `readOnly = true`。
- 异步方法必须通过 Spring Bean 调用才会生效，不能在同类内部自调用；线程池使用 `AsyncConfig` 中的配置。

## Controller 规范

- 标准 CRUD Controller 必须继承：

```java
public class UserController extends BaseController<IUserService, User, UserVO, UserReq> {
}
```

- 新业务 Controller 必须标注 `@RestController`、`@RequestMapping`、`@Tag`；需要自动权限时补充 `@ModuleInfo`。
- 自定义接口必须标注 `@Operation`，说明接口语义，不写误导性的描述。
- 请求体使用 `@Valid @RequestBody`；路径参数、查询参数需要校验时使用 Bean Validation 注解。
- 后台业务接口默认采用项目既有风格：`POST + @RequestBody`，参数和 `id` 放在请求体中，例如 `/getById`、`/delete`、`/publish`、`/task/approve`。新后台业务模块不得新增 `/resource/{id}`、`/task/{taskId}/approve` 这类 RESTful 路径；确需使用 `@PathVariable` 的资源型接口（如文件下载、预览、公开回调、字典 options）必须在代码和模块文档中说明原因。
- Controller 的 `@RequestMapping` 不得叠加过期业务别名；例如 `com.lawoffice.workflow` 下接口统一使用 `/workflow`，管理端使用 `/workflow/admin/...`。
- 不在 Controller 中手动拼接大量业务数据；调用 Service 返回 VO 或简单结果。
- 自定义接口优先让异常交给 `GlobalExceptionHandler` 统一处理。不要把未知异常的 `e.getMessage()` 直接返回给前端。
- 文件下载/导出接口必须设置响应头、文件名编码、Content-Type，并处理写出失败日志。
- Controller 按现有模块入口风格划分。工作流用户运行时能力统一放在 `RuntimeController`，并保持运行时接口当前权限风格；流程定义、模型安全校验等管理端能力单独 Controller，放 `/workflow/admin/...` 并复用 `workflow:process:*` 等稳定权限前缀。

## Service 规范

- 标准业务 Service 接口继承 `IBaseService<E, V>`，实现继承 `BaseServiceImpl<M, E, V>`。
- 业务 Service 必须按接口和实现拆分：接口放在 `service` 包并以 `I` 开头，实现放在 `service.impl` 包并以 `Impl` 结尾；调用方优先依赖接口。
- 非 CRUD 的业务协作服务也必须提供接口和实现，例如租户默认数据同步、用户-租户关系同步、授权范围校验、租户上下文执行等。
- 复杂业务必须拆成小的私有方法：规范化、校验、查询、组装、持久化分别命名。
- 写操作必须考虑事务。跨多张表写入、先删后插、批量导入、权限分配必须有事务。
- 校验失败抛出 `IllegalArgumentException` 或项目业务异常，由全局异常处理返回 400/业务码。
- 不在 Service 返回敏感字段，如密码、salt、token 原文。
- 批量操作避免逐条无事务写入；如必须逐条处理，要明确失败策略：全量回滚、跳过失败、返回失败明细。
- 认证、权限、租户、审计、逻辑删除属于核心规则，扩展时优先复用现有工具和上下文。
- Service 颗粒度以“一个稳定业务能力”为上限。一个 Service 同时长期依赖多类互不相关 Mapper，或同时处理配置、运行时动作、消息、附件、图谱等多个业务方向时，必须拆分为门面 Service + 多个协作 Service；门面只编排，不承载细节规则。

## 业务文档接入规范

- 业务模块涉及附件上传、绑定、解绑、查询或下载时，必须优先复用 `ISysFilesService` 的通用能力：`uploadFile`、`bindFile`、`unbindFile`、`listFilesByBiz`、`listFilesByBizForOwner`、`getFileById`、`downloadFileContent`。不要在业务模块内重复实现文件元数据表、对象存储 key、业务关联表或下载流处理。
- 通用 `uploadFile` 上传成功后注册事务回滚清理，仅在所属事务回滚时移除本次新上传的对象；上传自身失败仍即时清理，正常提交保留对象。业务多文件上传、记录及审计写入必须共用事务，后续上传或审计失败会清理此前本次上传对象，不删除已有共享文件。清理失败不覆盖原始业务异常。
- 业务附件与业务数据的关系统一写入 `sys_file_relation`，其中 `biz_type` 使用稳定的模块业务类型，`biz_id` 使用业务数据主键。`biz_type` 一经上线不得随意修改；确需修改时必须提供数据迁移 SQL，并同步接口、前端和模块文档。
- 需要在“业务文档”分类中展示的业务模块，必须实现 `IBusinessDocumentProvider` 并注册为 Spring Bean。Provider 至少声明 `bizType()`、`moduleName()` 和 `canAccess(...)`；如业务数据目录需要展示标题、编号等核心字段，必须实现 `resolveRecordNames(...)` 批量返回名称，禁止在文档中心按具体业务模块写 `if/else`。
- `IBusinessDocumentProvider.canAccess(...)` 是业务文档的数据权限入口，必须按当前用户、租户和业务状态校验访问权，例如发起人、接收人、审批人、成员范围等。不能只判断文件上传人，也不能信任前端传入的用户、租户或部门参数。
- 业务文档目录结构由文档中心统一生成：一级为业务模块虚拟目录，二级为业务数据虚拟目录，具体业务数据目录下展示业务附件和用户个人整理文件夹。业务模块只负责维护附件关系和访问判断，不直接创建这些虚拟目录。
- 业务附件不允许在文档中心上传、重命名或删除。新增、删除、解除关联等生命周期必须由业务模块发起；文档中心只负责查询、下载鉴权和个人归类展示。
- 业务文档个人归类由文档中心通过 `sys_file_relation` 的个人整理关系维护，不改变业务附件原始 `parent_id` 和业务绑定关系。业务模块不得依赖个人归类关系作为业务事实。
- 新增业务文档 Provider 时，必须补充或检查模块文档，说明 `biz_type`、业务目录名称、目录展示核心字段、访问权限规则和附件生命周期；涉及数据库字段含义变化时同步 `sql/建表脚本.sql` 与数据库文档。

## 注释规范

- Service 接口的公共方法必须写 JavaDoc，说明业务语义、关键约束、参数和返回值。
- 实现类中不在接口里的 `private` 方法，凡是承载业务规则、数据同步、权限校验、租户上下文切换、软删恢复或复杂查询组装的，必须写方法级注释。
- 关键代码分支要说明“为什么这样做”，例如：为什么逻辑删除而不物理删除、为什么恢复已删除关系而不重复插入、为什么授权不能超过当前操作人权限、为什么默认数据同步不覆盖租户已有数据。
- 简单 getter/setter、纯粹一眼可读的局部变量赋值不需要机械注释；禁止写只复述代码的空泛注释。

## Entity / Req / VO / DTO

- Entity 继承 `BaseEntity` 或 `BaseTenantEntity`，使用 `@TableName` 指定表名。
- Entity 字段使用 Java 驼峰命名，数据库字段使用下划线命名，由 MyBatis-Plus 映射。
- 敏感字段必须限制查询或输出，如 `password` 使用 `@TableField(select = false)`，导出时使用 `@ExcelIgnore`。
- Req 继承 `BaseReq`，使用 Jakarta Bean Validation：`@NotBlank`、`@Size`、`@Pattern`、`@Email`、`@Min`、`@Max`。
- 新增和修改校验规则不一致时，优先使用校验分组或在 Service 中明确区分 create/update。
- VO 继承 `BaseVO`，只返回前端需要的字段。不要把 Entity 全量字段作为 VO 偷懒返回。
- DTO 用于内部流程和上下文传递，避免暴露给 HTTP 接口。
- 使用 Lombok 时保持克制：Entity/Req/VO 可用 `@Data`；有不变量、复杂构造或安全字段时手写方法更清晰。

## MyBatis-Plus 与数据库

- 普通查询优先使用 `LambdaQueryWrapper`，避免字符串字段名写错；动态筛选协议统一走 `QueryWrapperBuilderUtils.build()`。
- 所有列表/分页默认过滤 `delete_flag = 0`，不得返回逻辑删除数据。
- 多租户数据必须继承 `BaseTenantEntity` 或接入租户过滤，不得绕过 `TenantContextHolder`。
- 分页使用 MyBatis-Plus `Page`，前端协议保持 `pageNum`、`pageSize`、`records`、`total`。
- 排序字段必须白名单校验，禁止把前端传入字段直接拼进 SQL。
- 唯一性必须同时有应用层校验和数据库唯一索引，避免并发重复写入。
- 禁止 N+1 查询。需要关联数据时批量查出 ID 集合，再一次性查询并组装 Map。
- 禁止在 Wrapper `.last()` 中拼接用户输入；只有固定 SQL 片段才允许使用。

## 返回与异常

- HTTP 响应统一使用 `BaseResult<T>`，成功使用 `BaseResult.success(data)`。
- 参数错误返回 400，未登录/登录过期返回 401，无权限返回 403，资源不存在建议返回 404 或业务错误码，未知错误返回 500。
- 业务校验失败不要返回 500；抛 `IllegalArgumentException` 或业务异常并由 `GlobalExceptionHandler` 处理。
- 日志记录完整异常堆栈，但返回给前端的 500 消息必须泛化，避免泄露 SQL、路径、密钥、内部类名。
- 新增异常类型时同步扩展 `GlobalExceptionHandler`，不要在各 Controller 重复 catch。
- `BaseResult.error(String)` 默认是 500，业务校验不要直接使用这个重载。

## 权限、认证与租户

- 自动权限基于 `@ModuleInfo` 和方法语义；自定义权限使用 `@RequiresPermission`。
- 新增菜单/按钮权限时同步后端权限数据、前端权限码和路由/按钮控制。
- 案件办理使用 `case:view` 和 `case:edit`。案由管理使用 `case:cause:view/edit`，项目类型管理使用 `case:project-type:view/edit`。服务端按当前租户和节点所属分类校验维护权限。
- 案件高级筛选由独立 `ICasePageService` 负责，只在 `ICaseAccessService.visible` 的当前租户可见范围上收紧。文本按字面包含匹配，转义 `%/_/!`；来源/状态同字段多选 OR、跨字段 AND，主办/协办/律助按角色关系中的用户 ID 匹配。五组日期均含结束日全天：首次收案取 `case_intake_info.create_time`；审核/申请结案取最新对应阶段尝试；结案通过先取最新结案尝试再判通过；合同生效只取有效文件关联的正式 `effective/terminated` 合同真实生效时间。金额排序与财务页保持汇总优先及收案应收回退口径；列表摘要和四阶段按页批量读取，不加载证件，不逐案查详情。`bid_status` 与 `internal_project` 是可空手工字段，不根据案件类型派生；涉外国家仅涉外服务为真时保存，切换为否显式写 NULL。
- 办案记录使用独立 `case_work_record` 和记录 `revision`，保存/删除不推进案件版本；工作日期和工作内容必填（内容最多5000字）。`case:edit` 且当前为本案主办律师才可新增，仅创建本人可编辑删除，管理员、协办律师、律助和草稿创建人均无隐含豁免。材料在记录保存的 multipart 请求内上传，支持 pdf/doc/docx/xls/xlsx/png/jpg/jpeg、每个最多10MB；复用 `sys_file_relation` 的 `case/work_record` 用途、FJ编号和案件文档 Provider。记录JSON仅保存本条材料关联ID，保留旧材料必须属于本记录/本租户本案；通用案件上传/解绑禁止维护此用途，修改删除仅解绑关系，不删除共享文件实体。
- 案件原中文编号 `case_no` 保留；只读 `case_serial_no` 由服务端按当前租户和上海自然月、跨案件类型分配 `NYYMMxxx`。案件持久化附件编号保存在 `sys_file_relation.file_no`，按单案及前缀独立递增：`HT` 为全部合同用途，`JA` 为六类结案附件共用，`FJ` 为其他案件附件，格式为前缀+案件流水号+三位序号。两个流水均最多 999；案件和文件覆盖、软删或解绑都不回退计数器或复用编号。上传在已锁定案件的事务中先分配编号、再上传、再只向本租户本案有效附件关系赋号；缺少流水号的历史案件先执行升级回填。编号仅从响应输出，不加入任何可写请求字段，通用系统文件服务只传递编号元数据，不承担案件取号。
- 结案资料复用案件文件接口，以 `closure_fee_receipt/closure_main_material/closure_result_document/closure_report/closure_form/closure_other` 六种用途分类，全部选填；已有正式合同只读引用，通用附件解绑禁止移除合同关系。生命周期返回 `canEditClosureMaterials` 统一控制有 `case:edit` 的本案办理人或租户管理员在结案提交前维护附件及心得；`case_record.lawyer_insight` 保存可空、最多 2000 字的律师心得，保存锁定案件并校验 `revision`，清空使用显式 NULL 更新。结案提交不得把这些附件或心得作为必填条件。
- 案件收案风控审核与意见填写复用案件查询权限并叠加当前租户的有效主管角色：风控为 `fengkong`，财务按“财务主管”角色名称识别。阶段待办来源为待审阶段实例；审核、撤回与意见保存锁定案件主记录并校验 `revision`，独立于审批中心工作流。
- 收案资料完整后，主办提交风控审核，在同一事务内完成成案阶段，开启合同阶段并给当前租户风控主管发送共享待办。主管核对收案信息，上传正式合同 PDF（最多 20MB），审核通过后案件进入结案阶段。正式合同上传校验后缀、MIME 和 PDF 文件头，重传替换本轮全部旧正式文件关联，每轮展示最新文件。通过前校验本轮有效正式合同；退回须填写原因，本轮合同及阶段记为 `rejected`，清零退回文件的 `required_flag`。具备案件编辑权限的主办可从 `contract_rejected` 或旧 `intake_approved` 调用 `/case/contract/submit` 创建下一轮待办。历史 `risk_review` 可完成原审核，通过即开启合同轮。已办保留各次尝试。
- 合同获取、函件和发票各自以申请记录作为共享待办事实，不创建审批中心流程；合同获取和函件由当前租户 `fengkong` 审核，发票由当前租户财务主管审核。提交为 `pending`，审核为 `approved/rejected`，保存审核人、时间、意见和申请自身 `revision`，拒绝意见 trim 后必填且最多 2000 字；申请提交校验案件版本，审核校验申请版本并在案件锁下完成，首位审核人处理后结束共享待办，已办只归实际审核人。发票审核通过不等同 `issued`，不直接累计开票金额。
- 合同/函件 options 返回服务端计算的 `canApply`；发票 options 继续直接执行 `requireCanApply`，不可申请时拒绝请求，不新增能力字段。三类记录详情均返回 `canReview`，查询和审核仍校验租户、案件可见范围及现有 `case:view/edit`。合同下载仅允许当前用户本人 `approved` 获取申请，逐次校验有效正式合同及文件关联；案件附件、文档中心、共享和通用文件内容读取同样执行此策略，不能凭文件所有权或他人申请绕过。
- 函件批量申请在同一事务及案件锁下先校验全部条目，再逐封保存独立 `pending` 申请、日志和通知，案件版本只推进一次。内置类型按字段白名单保存至 `case_letter` 共用列，不保存切换类型后不适用的内容；其他/自定义类型要求名称和内容。自取地点手填，快递复用本人地址簿并独立保存地址快照，收函单位不得与快递收件人混用。
- 发票申请列表不返回完整 `identityNumber`；申请详情仅向申请人本人或当前租户财务主管返回完整证件号，其他有案件查看权的人员不返回该字段。历史合同获取申请升级后默认 `pending`，须经风控审核通过才恢复下载授权，不可在迁移中批量置为通过。
- 发票分配任一人员不同意即在同一事务内将整单退回，结束该发票全部确认和财务待办，通知本案主办调整。重提须校验发票版本、主办身份、编辑权限、分配合计及原收费可用性，同一申请创建新一轮分配 ID，其他人员重新确认。旧轮实际确认的已办从业务动作保留，主办调整待办使用 `invoice_allocation_adjustment`。
- 案件待办、工作台与消息统一携带 `caseId`；申请记录附 `requestType=contract|letter|invoice`、`requestId`，收款沿用 `tab=finance`、`receiptId`。待办 `stageCode` 包括 `intake/contract/receipt` 及 `contract_application/letter_application/invoice_application`；申请和阶段按记录独立保留，不能按案件去重或将 `bizId` 当案件 ID。
- JWT 解析、Redis token、Shiro Realm、过滤器链路必须保持单一职责，不在业务 Service 中手动解析 token。
- 当前用户信息从 `RequestContext` 或请求过滤器写入属性中获取，避免信任前端传入的用户名、用户 ID、租户 ID。
- 登录日志不得输出密码、token 全文、身份证号、手机号全量等敏感信息。
- 密码必须使用 BCrypt 等安全哈希，不使用 MD5/SHA 明文摘要；修改密码要校验复杂度和旧密码。
- 租户上下文必须在请求结束清理，避免线程复用导致数据串租户。

## 日志与审计

- 使用 Lombok `@Slf4j`，禁止 `System.out.println`。
- Controller 不手写通用操作日志，优先依赖 `AutoLogAspect` 和 `@AutoLog`。
- 日志级别：`debug` 记录诊断细节，`info` 记录关键业务成功动作，`warn` 记录可预期失败，`error` 记录系统异常。
- 日志必须脱敏：密码、token、身份证、手机号、邮箱、密钥、文件绝对路径不能明文完整输出。
- 审计字段统一由 `EntityFillUtils` 和 `RequestContext` 填充，不在各业务里随意写死。

## 文件、Excel、MinIO

- 上传文件必须校验大小、后缀、MIME、空文件和文件名安全，不能信任原始文件名。
- MinIO object key 由服务端生成，避免路径穿越和覆盖。
- Excel 导入必须限制最大行数，逐行校验并返回清晰错误；大批量导入要考虑事务和内存。
- Excel 导出默认过滤逻辑删除和租户数据，避免导出敏感字段。
- 文件流必须使用 try-with-resources 或框架托管，避免泄漏。

## 配置与依赖

- 禁止提交真实数据库密码、Redis 密码、MinIO 密钥、JWT 密钥。生产配置使用环境变量、加密配置或部署平台注入。
- 新增依赖前先确认 JDK 17、Spring Boot 3、Jakarta 兼容性。
- 不引入与现有栈重复的框架，例如另一个 JSON 框架、另一个 ORM、另一个权限框架，除非任务明确要求。
- 配置属性要有默认值或启动期校验，避免运行到业务路径才报空指针。
- Profile 差异只放必要配置，不复制整份配置文件。

## 测试与验证

- 普通代码变更至少运行：

```powershell
.\mvnw.cmd -q -DskipTests compile
```

- 修改 Service 业务规则时补充单元测试；修改 Mapper/SQL/事务时补充集成测试。
- Spring Boot 3 推荐使用 `spring-boot-starter-test`、JUnit Jupiter、MockMvc；涉及真实数据库/Redis/MinIO 时优先使用 Testcontainers 或明确说明本地依赖。
- 测试命名表达行为：`shouldRejectDuplicateUsernameWhenCreateUser`。
- 测试数据必须可重复运行，不能依赖生产数据或个人本地环境。
- 无法运行验证时，最终回复必须说明原因和剩余风险。

## 数据库规范

- 主键统一使用 `id`，当前项目约定字符串 ID，长度与建表脚本保持一致。
- 外键字段命名为 `xxx_id`，即使不声明数据库外键，也要建立必要索引。
- 表必须包含审计字段和逻辑删除字段：`create_time`、`create_by`、`update_time`、`update_by`、`delete_flag`。
- 多租户表必须包含 `tenant_id` 并建立组合索引。
- 唯一索引命名 `uk_表名_字段`，普通索引命名 `idx_表名_字段`。
- 字段长度以业务真实上限为准，不机械追求 2 的幂；需要与前端校验、Req 校验、数据库三处一致。
- 枚举/状态字段要有注释，Java 侧要有常量或枚举表达。

## 项目约定

- 标准 CRUD 优先复用 `BaseController` 的 `/list`、`/page`、`/getById`、`/save`、`/batchSave`、`/delete`、`/batchDelete`、`/import`、`/export`。
- 树形管理页默认复用 `BaseController` 的 `/list` 返回扁平数据，由前端根据 `id`/`parentId` 组树；后端保留 `TreeEntity`/`TreeTenantEntity`、`TreeVO`、`TreeUtils` 和 `TreeServiceImpl` 中的父级校验、禁止循环引用、删除前子节点检查等 Service/Util 层能力。只有角色授权树、运行时菜单路由等确实需要服务端裁剪和组装的场景，才提供专用树接口。
- `BaseApi` 前端协议依赖后端分页返回字段 `records`、`total`、`pageNum`、`pageSize`，后端修改时必须同步前端。
- `BaseServiceImpl` 中的逻辑删除规则是项目默认行为，新查询不得绕过。
- 权限模块与前端 `src/constants/permissions.ts` 强绑定，新增权限必须双端同步。
- 涉及数据库字段枚举、状态码或字段含义时，必须先参考 `sql/建表脚本.sql` 对应字段注释；Java 常量/枚举、Req/VO 注释、Service 校验、初始化 SQL 和前端协议必须与建表脚本保持一致。
- 中文注释或文案出现乱码时，优先确认文件编码和终端编码，不要盲目整文件重写。

## 持续完善清单

- 引入业务异常体系后，在本文件补充异常类、错误码和返回规范。
- 完善测试基础设施后，补充测试目录、Testcontainers 配置和最低覆盖要求。
- 新增业务域时，把稳定的 Controller/Service/Mapper/SQL 模式沉淀到本文件。
- 调整认证、租户、权限、导入导出协议时，同步更新本文件、前端规范和相关 README。

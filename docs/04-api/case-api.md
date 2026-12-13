# 案件管理接口

## 合同申请与费用收取

| 方法与路径 | 请求参数 | 说明 |
| --- | --- | --- |
| `POST /case/contract/application/options` | `{id}` | 返回有效的已审核正式合同、案件版本、自取地点、本人申请记录及 `canApply`；具备合同申请权限时，同时返回当前用户在当前租户下的快递地址簿。结案提交进入待审核、结案审核不通过待补充及结案通过后的只读归档状态均不允许申请，`canApply=false` 且不返回地址簿。申请入口和提交均依据 `canApply`。 |
| `POST /case/contract/application/apply` | `{caseId, revision, contractId, contractType, copies, deliveryMethod, remark?}` | 具备案件编辑权限的办理人或本租户管理员可在允许申请的案件状态下申请；结案提交后（含结案待审及结案审核不通过待补充状态）接口拒绝新申请。合同类型为 `formal`，份数为 1–9999。取件方式为 `pickup` 或 `express`，快递还需填写 `recipientName`、`recipientPhone`、`recipientAddress`。保存 `pending` 获取申请并推送当前租户风控主管共享待办及消息。 |
| `POST /case/contract/application/list` | `{caseId}` | 查询可见案件的合同获取申请列表，返回申请状态、审核快照、申请版本及当前用户的 `canReview/canDownload`。 |
| `POST /case/contract/application/detail` | `{id}` | 按申请 ID 查询申请资料、关联案件及审核信息，供统一记录抽屉查看/审核。 |
| `POST /case/contract/application/review` | `{id, revision, result, comment?}` | 当前租户 `fengkong` 风控主管审核待审获取申请；`revision` 为申请自身版本，结果为 `approve/reject`。通过后为 `approved`，不通过为 `rejected`。 |
| `POST /case/contract/application/address/save` | `{caseId, recipientName, recipientPhone, province, city, district, detailAddress, postalCode?, defaultFlag?}` | 具备案件编辑权限的办理人或本租户管理员可新增或更新自己的快递地址；地址按租户和用户隔离，合同、函件与发票共用。 |
| `GET /case/contract/application/download/{applicationId}` | 路径参数 `applicationId` | 仅本人 `approved` 获取申请可下载；逐次核对案件可见范围、所选正式合同和文件关联是否有效后返回文件流。合同签章审核通过不能替代获取申请审核。 |
| `POST /case/finance/detail` | `{id}` | 返回财务汇总、流水、发票、案件版本及 `canSubmitReceipt/canSubmitAdjustment/canSubmitTransaction`。完整财务视图的 `invoices[].allocatedReceiptAmount` 为该票已被收费占用的原始金额，单位为元。收支填报能力仅当前租户财务主管可用。受限财务视图返回本案发票和当前用户 ID，供页面展示本人分配，汇总数值为空，收支列表为空。单条流水的 `canEdit/canDelete` 由服务端按财务主管权限、案件状态及开票情况计算，已开票明细均返回 `false`。新建记录保存即生效，不生成审核待办。 |
| `POST /case/finance/receipt/submit` | `{caseId, revision, feeType, amount, idempotencyKey, remark?}` | 兼容旧版收费填报请求，服务端按财务主管权限校验并直接保存生效，不生成审核待办。金额最多两位小数，并受案件可收余额限制。 |
| `POST /case/finance/receipt/confirm` | `{caseId, revision, transactionId}` | 仅兼容历史待确认收费记录；新建收支明细保存时已直接生效，不调用该接口。 |
| `POST /case/finance/transaction/submit` | `{caseId, revision, transactionType, amount, feeType?, counterpartyName?, accountNumberSnapshot?, bankName?, occurredAt?, paymentMethod?, invoiceStatus?, invoiceId?, voidAmount?, reserveFlag?, reserveAmount?, approvalReference?, refundReason?, idempotencyKey, remark?}` | 仅当前租户财务主管可新增收费、退费、退票或退票退费明细。该接口名称为兼容既有调用保留，调用后直接保存生效，不生成待办。`transactionType` 为 `receipt/refund/invoice_void/invoice_refund`。纯退票不涉及付款方/收款方名称。可提供业务发生时间，未提供时按保存时间记录。收费已开票时必须关联本案已审核或已开具发票，未开票时清空发票关联。退费可选关联发票。发票卡按关联收支流水汇总已收金额。 |
| `POST /case/finance/transaction/update` | `{caseId, revision, transactionId, amount, feeType?, counterpartyName?, accountNumberSnapshot?, bankName?, occurredAt?, paymentMethod?, invoiceStatus?, invoiceId?, voidAmount?, reserveFlag?, reserveAmount?, approvalReference?, refundReason?, remark?}` | 仅当前租户财务主管可修改收支明细，已开票明细拒绝修改，按已保存的开票情况校验。保存后立即生效并更新汇总，修改日志记录发生变化的字段及前后值。收费编辑沿用新增的开票关联与金额规则，计算剩余额度时排除当前收费原金额。 |
| `POST /case/finance/transaction/delete` | `{caseId, revision, transactionId}` | 仅当前租户财务主管可删除收支明细，已开票明细拒绝删除，按已保存的开票情况和案件版本校验并软删除。 |
| `POST /case/finance/transaction/review` | `{caseId, revision, transactionId, result: approve|reject, comment?}` | 仅供历史遗留待审核记录兼容；新建和编辑的四类收支明细不调用审核接口。 |
| `POST /case/finance/transaction/complete` | `{caseId, revision, transactionId, occurredAt}` | 仅供历史遗留待结算退款记录兼容；新保存的退款和退票退费已按录入信息完成结算并即时计入汇总。 |
| `POST /case/finance/reserve/complete` | `{caseId, revision, allocationId, amount, occurredAt, reserveFlag?, idempotencyKey?, remark?}` | 仅当前租户财务主管可为已审核发票分配人员多次登记支付。reserveFlag 为 true 表示预留款，省略时兼容为 true，为 false 表示普通款。服务端串行校验对应可付余额，保存 reserve_payment 或 allocation_payment 流水。idempotencyKey 用于重试去重。 |

收费的 `invoiceStatus` 取 `unissued`（未开票）或 `issued`（已开票）。`issued` 必须提供 `invoiceId`，`unissued` 会显式清空已有关联。兼容历史调用省略状态时，服务端按是否提供发票 ID 推断开票情况。已保存为 `issued` 的收支明细禁止编辑和删除，历史收费开票情况为空且已关联发票时同样执行该限制。关联收费的原始金额合计不能超过发票金额，待确认、待审核和已批准收费均占用额度，历史 `transactionStatus=pending/confirmed` 且审批状态为空的收费沿用相同规则，已取消、已驳回和已删除收费不占用。退款不释放收费关联额度。服务端在案件锁内使用当前读校验剩余额度，阻止并发超额关联。被待审核发票申请预占的收费须先完成原申请审核，才能手动关联其他已开票发票。

`case_export` 通过生命周期接口记录导出动作。前端用案件详情、收案资料和财务汇总生成 A4 预览，点击「打印」打开浏览器打印对话框。

## 函件申请

| 方法与路径 | 请求体 | 说明 |
| --- | --- | --- |
| `POST /case/letter/options` | `{id}` | 返回案件 `caseId/caseTitle/revision`、当前用户 `canApply`、函件内容默认值 `defaults` 和当前用户快递地址簿 `addresses`。默认值来源于本案委托人、律师、案由及当前租户资料，出函日期默认为当天；案件阶段等不确定字段留空，由申请人填写。可申请时返回本人地址簿，地址簿与合同、发票共用。 |
| `POST /case/letter/applyBatch` | `{caseId, revision, letters: [{letterType, letterTitle?, content, copies, deliveryMethod, pickupLocation?, deliveryRecipientName?, deliveryRecipientPhone?, deliveryRecipientAddress?, remark?}]}` | 一次申请可添加多封函件；在同一事务中校验案件版本、申请权限和全部函件，全部成功后推进一次案件版本。每封函件单独保存为 `pending` 申请并生成风控主管待办及消息；任一项无效则整批不保存。 |
| `POST /case/letter/apply` | `{caseId, revision, letterType, letterTitle, recipientName?, remark?}` | 保留既有单封申请协议兼容旧调用方；现行申请界面使用 `applyBatch` 提交结构化内容和取件资料。 |
| `POST /case/letter/address/save` | `{caseId, recipientName, recipientPhone, province, city, district, detailAddress, postalCode?, defaultFlag?}` | 校验当前用户可申请本案函件后，新增或更新本人快递地址；复用合同、发票地址簿及默认地址规则。 |
| `POST /case/letter/list` | `{caseId}` | 查询可见案件的有效函件申请列表。 |
| `POST /case/letter/detail` | `{id}` | 查询函件资料、`content`、份数及取件地址快照、状态、审核快照、申请版本及 `canReview`。历史未录入的内容及取件方式为空。 |
| `POST /case/letter/review` | `{id, revision, result, comment?}` | 当前租户 `fengkong` 风控主管审核待审函件；校验申请自身版本，结果为 `approve/reject`，状态变为 `approved/rejected`。 |

`letterType` 使用当前租户 `case_letter_type` 字典值。12 种内置函件的名称由类型生成；选择「其他」或租户自定义类型时，`letterTitle`（函件名称）和 `content.customContent` 必填。每批支持 1–50 封函件，份数 `copies` 为 1–9999 的整数，`remark` 最多 1000 字。`deliveryMethod` 沿用合同的 `pickup/express`：自取时手动填写 `pickupLocation`，快递时从本人地址簿选择地址，提交 `deliveryRecipientName/deliveryRecipientPhone/deliveryRecipientAddress` 快照。新增地址使用 `POST /case/letter/address/save`，复用合同及发票地址保存能力，按租户和当前用户隔离；函件的收函单位与快递收件人分别保存。

`content` 是统一内容对象，三组界面使用字段配置展示及校验，各类型只保存适用字段。日期 `issueDate/validUntil` 使用 `YYYY-MM-DD`；`caseStage` 使用函件阶段编码 `investigation/prosecution/first_instance/second_instance/protest/appeal/retrial/execution`（侦查、审查起诉、一审、二审、抗诉阶段、申诉阶段、再审、执行），`peopleCount` 为正整数字符串。字段及最大长度如下，必填范围按下一表确定，`lawyerPhone` 可选。

| 内容字段 | 含义及长度 |
| --- | --- |
| `clientName / lawFirmName / lawyerName` | 委托人 / 律所名称 / 律师姓名，各 200 字；多个律师可用顿号分隔。 |
| `cause / appellant / defendantName` | 案由 500 字 / 申诉人 200 字 / 被告人、犯罪嫌疑人或上诉人 200 字。 |
| `agencyItem / agencyAuthority / caseStage` | 代理事项项次 20 字 / 代理权限 1000 字 / 案件阶段编码 32 字。 |
| `recipientOrganization / investigationMatter` | 收函单位 200 字 / 调查事项 1000 字。 |
| `issueDate / validUntil / lawyerPhone` | 出函日期 / 有效期截止日期 / 律师电话 30 字。 |
| `peopleCount / specificMatter / lawyerContact` | 人数 10 字 / 具体事宜 1000 字 / 律师通讯地址或联系方式 500 字。 |
| `appraisalMatter / existingProblem / meetingLocation / partyName` | 鉴定、勘验事项 1000 字 / 存在的问题 1000 字 / 会见地点 500 字 / 当事人 200 字。 |
| `customContent` | 其他或自定义函件内容，最多 2000 字。 |

| 分组及函件类型 | 内容必填字段 |
| --- | --- |
| 委托书：担任申诉代理人 | 委托人、律所名称、律师姓名、案由、申诉人、出函日期。 |
| 委托书：担任辩护人 | 委托人、律所名称、律师姓名、犯罪嫌疑人/被告人、案由、案件阶段、出函日期。 |
| 委托书：担任诉讼代理人 | 委托人、律所名称、律师姓名、案由、代理事项项次、代理权限、案件阶段、出函日期。 |
| 介绍信：律师调查专用介绍信 | 收函单位、律师、调查事项、出函日期、有效期。 |
| 介绍信：律所介绍信 | 收函单位、律师、人数、具体事宜、有效期、出函日期。 |
| 办案函/申请书：重新鉴定、勘验申请书 | 收函单位、律师、律师通讯地址或联系方式、案由、犯罪嫌疑人/被告人、鉴定/勘验事项、出函日期、存在的问题。 |
| 办案函/申请书：会见函、接受指定辩护函 | 收函单位、律师、案由、被告人/犯罪嫌疑人、出函日期。 |
| 办案函/申请书：律师事务所函(刑附民-诉讼代理人) | 收函单位、委托人、律师、案由、当事人、出函日期。 |
| 办案函/申请书：律师事务所函(法院)、律师事务所函(公安、检察院) | 收函单位、委托人、律师、案由、被告人/犯罪嫌疑人（法院函含上诉人）、出函日期。 |
| 办案函/申请书：申请会见函(国恐案) | 收函单位、律师、会见地点、案由、犯罪嫌疑人、出函日期。 |

## 发票申请

| 方法与路径 | 请求体 | 说明 |
| --- | --- | --- |
| `POST /case/finance/invoice/options` | `{ "id": "案件ID" }` | 直接校验当前用户可申请权限，允许时返回可开票委托人、有效合同、未关联发票的已完成收费 unlinkedReceipts（id/amount/counterpartyName/occurredAt）和案件版本，不返回 `canApply`；不可申请时拒绝请求。完整证件号仅在具备案件编辑权限且属于本案办理人或当前租户管理员时返回；个人返回身份证号，机构返回统一社会信用代码（现有主体资料中保存的税务识别号）。 |
| `POST /case/finance/invoice/review/options` | `{id: "发票申请ID"}` | 仅当前租户财务主管可查询审核可选的本案有效合同和未关联发票收费；与申请人使用的 `/options` 分离，不返回委托人证件信息。 |
| `POST /case/finance/invoice/apply` | `{ "caseId": "案件ID", "revision": 3, "partyId": "委托人ID", "generalTaxpayer": true, "contactAddress": "联系地址", "contactPhone": "联系电话", "amount": 1000, "serviceItem": "律师费", "quantity": 1, "allocationMode": "ratio", "allocations": [{"subjectId": "成员用户ID", "ratio": 100}], "paid": false, "collectionMethod": "courier", "recipientName": "收件人", "recipientPhone": "手机号", "province": "省", "city": "市", "district": "区", "detailAddress": "详细地址" }` | 保存 `pending` 发票申请及分配快照、推进案件版本并记录关联业务动作，主办律师自动同意，向其他分配人推送确认待办及消息。其他人员全部同意后推送财务主管审核待办，只有主办律师时直接推送财务审核。比例模式合计必须为 100%，金额模式合计必须等于发票金额；金额精确到分，比例精确至四位小数。成员须为本案主办律师、协办律师或律助。 |
| `POST /case/finance/invoice/list` | `{ "id": "案件ID" }` | 查询当前用户可见案件的有效发票申请；证件号不在申请记录列表返回。每条记录返回 `canEditIssueInfo`，仅当前租户财务主管对审核通过或已开票记录得到 `true`。 |
| `POST /case/finance/invoice/detail` | `{id}` | 按发票申请 ID 返回申请资料、审核快照、申请版本、`canReview`、`canEditIssueInfo` 和 `canResubmitAllocation`，供统一记录抽屉查看/审核、登记开票信息或调整分配。完整 `identityNumber` 仅返回给申请人本人或当前租户财务主管；其他有案件查看权的人员不返回该字段。 |
| `POST /case/finance/invoice/review` | `multipart/form-data`：`id`、`revision`、`result`、`comment?`、`invoiceNumber?`、`ticketType?`、`issuedAt?`、申请可选资料及重复字段 `receiptIds`、文件 part `file?` | 当前租户财务主管审核待审发票，校验发票自身版本。`approve` 时必须提供 `invoiceNumber`、`ticketType`、`issuedAt` 和文件 part `file`，且须待其他分配人全部同意；开票信息、收费关联、预留款计提、文件关联与审核状态在同一事务保存，成功后置 `issued` 并计入累计开票。发票文件仅主办律师及财务主管可下载。`ticketType` 取 `personal` 或 `company`。`reject` 置 `rejected`，拒绝意见必填，不要求开票信息或文件。 |
| `GET /case/finance/invoice/download/{id}` | `id` 为发票申请 ID | 仅主办律师或当前租户财务主管可下载已审核通过的发票附件；下载前再次校验案件和发票状态。 |
| `POST /case/finance/invoice/issue` | JSON `{id, revision, invoiceNumber, ticketType, issuedAt}` 或包含相同字段和可选文件 `file` 的 `multipart/form-data` | 仅当前租户财务主管可为历史 `approved` 发票补录，或更正 `issued` 发票的开票信息。发票号码、票据类型及开票时间必填，`ticketType` 取 `personal` 或 `company`；校验发票申请版本及当前租户发票号码唯一性，推进案件版本并记录业务审计。传入 `file` 时补传或替换当前电子发票，支持 PDF、PNG、JPG、JPEG，单文件上限 20 MB。省略 `file` 时保留原附件。 |
| `POST /case/finance/invoice/allocation/confirm` | `{id, result: agreed\|rejected, comment?}` | 仅本人可确认属于自己的分配比例/金额，拒绝时意见必填。任一人拒绝即将发票置为 `rejected` 并推进申请版本，取消该发票全部分配确认及财务审核待办并结束相应消息动作，向主办律师发送调整分配待办及消息。只返回当前用户有权看到的分配信息。 |
| `POST /case/finance/invoice/allocation/resubmit` | `{id, revision, allocationMode, allocations: [{subjectId, ratio?, amount?}]}` | 具备 `case:edit` 的本案主办律师在案件允许申请发票时调整退回申请的分配，`id` 为原发票申请 ID，`revision` 为发票自身版本。要求申请为 `rejected` 且当前有效分配中存在 `rejected`，按本案有效成员和原发票金额校验分配合计，重新校验原选收费的可用性。在案件锁及同一事务内软删旧轮分配、生成新 ID 的分配记录，原申请恢复 `pending` 并推进版本。主办律师自动同意，其他人员重新确认，全部同意后进入财务审核，旧轮确认结果、拒绝意见及本人已办保留。 |
| `POST /case/finance/invoice/address/save` | `{ "caseId": "案件ID", "recipientName": "收件人", "recipientPhone": "13800000000", "province": "省", "city": "市", "district": "区", "detailAddress": "详细地址", "defaultFlag": true }` | 新增或更新当前用户在当前租户内的快递地址。设为默认时会清除该用户其它地址的默认标记；地址列表随 options 接口返回。 |

申请扩展字段包括 `unit`、`specification`、`payer`、`paidAt`、`email`、`contractId`、`pickupLocation`、`postalCode`、`remark` 和 `financeRemark`。`collectionMethod` 为 `pickup` 或 `courier`。`paid/payer/paidAt/email/contractId/collectionMethod/pickupLocation` 均选填，财务审核时可补填，付款日期为 `YYYY-MM-DD`。审核的 multipart 请求省略值为 `null` 或 `undefined` 的可选字段，`paid=false` 正常传递，`receiptIds` 空数组使用空字符串字段明确清空关联收费选择。`paid=true` 时可通过 `receiptIds` 多选本案未关联发票的已完成收费，申请只保存选择，审核通过时再校验并原子关联；收费已被其他发票关联时整笔审核回滚。新建申请的状态为 `pending`，发票类型依据一般纳税人选项保存为 `special` 或 `normal`。`allocationMode` 为 `ratio` 或 `amount` 并保存在发票申请，分配项为 `{subjectId, ratio? , amount?}`，成员信息由 options 返回。财务主管可查询完整分配。对仅以协办律师、律师助理或业务员身份查看本案的人员，财务详情、发票列表和发票详情均按当前用户 ID 筛选 `allocations`，返回本人的 `allocationRatio` 和 `allocationAmount`。没有本人分配的发票仍可查看，`allocations` 为空数组。

发票返回 retentionRatio 及 canRegisterPayment。分配返回 payableTotal/reservePayable/paidTotal/reservePaid 和 payments 支付记录，单条支付包括 id/amount/reserveFlag/occurredAt/operatorName/remark。已付总额含普通款与预留款。受限人员仍仅返回本人分配和支付记录。审核通过时按租户 RetentionRatio 配置快照计算应付预留款，初始比例0，0.1表示10%，历史已审核金额保留。

`canResubmitAllocation` 仅在当前用户具备 `case:edit`、是本案主办律师、案件允许申请发票、申请状态为 `rejected` 且当前有效分配含拒绝记录时返回 `true`。重提采用原发票金额，比例模式合计为 100%，金额模式合计为原发票金额。

三类申请提交携带案件 `revision`，审核请求的 `revision` 则来自申请详情。统一审核结果为 `approve/reject`，意见最多 2000 字，`reject` 时 trim 后必填。记录返回 `reviewerUserId/reviewerName/reviewedAt/reviewComment`、`revision` 和服务端计算的 `canReview`。首位主管在事务及版本校验下处理后结束共享待办，已办归实际审核人；其他主管不能覆盖已处理结果。合同下载额外返回并校验 `canDownload`，案件附件、文档中心、共享与通用文件内容接口不能绕过本人已通过获取申请的约束。

统一返回 `BaseResult`。案件列表分页字段为 `pageNum`、`pageSize`、`records`、`total`。后台 JSON 接口采用 `POST + body`。文件下载和静态 Excel 模板使用 `GET`，因为响应为二进制流。

## 权限码

| 权限码 | 用途 |
| --- | --- |
| `case:view` | 查询可见案件、附件、收案资料与变更记录、案由选项。案件操作日志仅主办律师、风控主管和财务主管可查询。 |
| `case:edit` | 包含查询，允许新建案件；主办律师固定为创建人且不可更换。仅主办律师可编辑案件、提交审核、维护收案资料和附件。协办律师、律师助理和业务员仅查看或下载。财务主管另可维护案件收支明细。 |
| `case:cause:view`、`case:cause:edit` | 查询或维护本租户案由，编辑包含查询。 |
| `case:project-type:view`、`case:project-type:edit` | 查询或维护本租户非诉项目类型，编辑包含查询。 |

普通用户仅可查看本人发起或参与的案件。已授予查询或编辑权限的当前租户管理员、平台管理员可查看当前租户的全部案件，但不能替换已确定的主办律师，也不因此获得案件编辑和审核提交权。主办律师固定为案件首次保存时的当前用户，负责编辑、维护收案资料和提交审核。协办律师、律师助理及业务员仅可查看或下载。操作日志仅主办律师、当前租户风控主管和财务主管可见。财务主管独立负责收支明细的新增、修改和删除，修改前后字段变化写入操作日志。收案保存后仍为 `draft`。主办律师执行 `intake_submit` 时，成案阶段完成，案件进入 `contract_pending`（`currentStage=contract`）。当前租户角色编码为 `fengkong` 的人员收到合同审核待办，可从案件详情查看已提交的收案资料。

## 案件

| 方法与路径 | 请求体 | 说明 |
| --- | --- | --- |
| `POST /case/page` | `{ "pageNum": 1, "pageSize": 20, "keyword": "", "caseType": "civil", "caseStatus": "draft" }` | 分页检索当前用户可见案件，筛选字段可省略。 |
| `POST /case/detail` | `{ "id": "案件ID" }` | 返回 `{ record, members, parties }`。当事人证件仅返回脱敏字段。`record.tenantName` 为本案所属租户名称（用于所属分所展示），`creatorName` 为本租户内解析的录入人姓名，无法解析时保留录入账号。 |
| `POST /case/save` | 案件草稿结构 | 新建草稿，或由本案主办律师按 `id`、`revision` 更新草稿并整体覆盖参与人和当事人。新建首次保存时服务端固定当前登录人为主办律师；后续保存不能替换或移除该关系。草稿录入人和管理员身份不能代替主办律师。首次保存时由服务端生成只读案件编号和案件名称，新建返回保存后的详情。 |
| `POST /case/delete` | `{ "id": "案件ID", "revision": 1 }` | 仅本案主办律师可逻辑删除草稿。 |
| `POST /case/intake/detail` | `{ "id": "案件ID" }` | 按案件可见范围查询案件、客户、收费资料和委托人选项，供风控主管在审核时只读查阅；无已保存资料时返回空对象和委托人列表。`receivedAt` 为首次保存收案资料的时间，未收案时为空。 |
| `POST /case/intake/save` | 收案资料结构 | 仅本案主办律师可在草稿下保存案件信息、选定委托人及客户联系方式、收费信息，推进案件 `revision` 并记录 `intake_save`；仍保持 `draft/intake`，不创建待审阶段。请求携带案件 `caseId`、`revision`；客户主体必须是该案件有效委托人。 |
| `POST /case/lifecycle/detail` | `{ "id": "案件ID" }` | 查询成案、合同、结案、归档四阶段状态、当前用户可执行按钮和动作记录，以及风控/财务意见。服务端按案件权限、角色和当前状态计算按钮；仅向主办律师返回案件编辑和审核提交动作，详情的 `canViewOperationLog` 表示能否查看案件操作日志。财务动作记录通过可选字段 `actionRecords[].transactionType` 返回同租户、本案关联流水的类型，取值见 `case_finance_transaction.transaction_type`；无法关联时为空。 |
| `POST /case/lifecycle/action` | `{ "caseId": "案件ID", "revision": 3, "actionCode": "intake_submit", "idempotencyKey": "..." }` | 提交风控审核时校验主办律师、案件版本和收案资料，完成成案阶段、创建合同待审阶段并发送合同审核待办。`archive_submit` 由主办律师提交后直接记入归档并置为 `archived`。 |
| `POST /case/lifecycle/review` | `{ "caseId": "案件ID", "revision": 3, "result": "approve", "comment": "审核意见" }` | 风控主管处理升级前仍处于 `risk_review` 的收案待办，通过后直接开启合同审核。`result` 为 `approve` 或 `reject`。写入阶段审核人、审核时间和审核意见，并同步详情页的最新风控意见。 |
| `POST /case/closure/review` | `{ "caseId": "案件ID", "revision": 4, "result": "approve", "comment": "审核意见" }` | 当前租户风控主管审核已提交的结案资料。通过后直接进入 `closed_unarchived/archive` 待归档只读状态；不通过进入 `close_rejected/closing`，可补充后重提。 |
| `POST /case/opinion/save` | `{ "caseId": "案件ID", "revision": 3, "opinionType": "risk", "opinion": "意见内容" }` | 保存风控或财务意见，`opinionType` 为 `risk` 或 `finance`，意见必填且最多 2000 字。对应主管角色、案件访问和版本由服务端校验，姓名和时间由服务端记录。 |
| `POST /case/closure/insight/save` | `{ "caseId": "案件ID", "revision": 3, "insight": "办理心得" }` | 保存选填律师心得，最多 2000 字，可传空字符串清空；校验案件版本和结案资料编辑能力，返回更新后的生命周期详情。 |
| `POST /case/todo/page` | `{ "pageNum": 1, "pageSize": 20, "done": false, "queryParams": { "caseNo_like": "粤敬德", "stageCode_in": ["intake"], "submittedAt_between": ["2026-12-01 00:00:00", "2026-12-06 23:59:59"] } }` | 查询当前用户有权查看的案件阶段审核、申请审核、财务交易或本人发票分配确认待办；`done=true` 查询本人已办。案件编号、名称和提交人支持 `like/eq/ne/in/likestart/likeend`；事项和状态支持 `in` 多选；提交时间和办理时间支持 `eq/gt/ge/lt/le/between`，日期筛选按完整日期边界传入。待办的状态仅为 `pending`，已办状态为 `approved/rejected/agreed/issued`，分别涵盖审核结果、分配确认及开票完成；旧收款 `confirmed` 数据在升级时转为 `approved`。待办列表开放案件编号、案件名称、事项、提交人、提交时间和状态筛选，已办列表另支持办理时间筛选。每条返回 `id/caseId/caseNo/caseTitle/stageCode/requestType/requestId/submitterName/status/submittedAt/reviewedAt`。阶段为 `intake/contract/closing`，申请为 `contract_application/letter_application/invoice_application`，财务交易阶段为 `receipt`，其 `requestType` 返回实际交易类型 `receipt/refund/invoice_void/invoice_refund`，`id` 为交易 ID，工作台、待办及消息以 `requestType` 和 `requestId` 打开对应交易详情，仍兼容旧链接的 `tab=finance&receiptId`。发票分配确认为 `invoice_allocation`。分配确认的 `id` 为本人分配记录 ID，`requestType=invoice`、`requestId` 为发票申请 ID，只返回当前用户自己的分配确认；同一案件其他分配人员分别收到各自待办，确认后进入本人已办。 |
| `POST /case/members/change` | `{ "id": "案件ID", "revision": 3, "members": [...] }` | 有案件编辑权限的管理员可在办理中调整案件参与人。 |
| `POST /case/history` | `{ "id": "案件ID" }` | 仅主办律师、当前租户风控主管或财务主管可查询脱敏案件变更快照。`operatorName` 与生命周期动作记录的同名字段均返回操作人姓名快照。旧记录仅存账号或缺少姓名时，由服务端按操作人 ID 关联本租户用户补充姓名。 |

生命周期详情中的 `riskOpinion`、`financeOpinion` 均为 `{ opinion, name, time }`，无已保存意见时为空。`canReviewIntake`、`canReviewClosure`、`canEditRiskOpinion` 和 `canEditFinanceOpinion` 表示当前用户可执行的审核/意见填写权限；结案审核通过后案件只读，`canEditClosureMaterials` 为 false。

生命周期详情还返回 `lawyerInsight`（可空的律师心得）和 `canEditClosureMaterials`（当前用户是否可维护结案附件及心得）。六类附件与心得均选填，结案提交不检查其数量或内容。结案中的正式合同只展示既有有效正式合同，继续执行原合同获取申请授权，不能从结案入口重新上传、移除或绕过获取限制。

待办、已办、工作台和站内消息的案件目标均为 `/case/management`，以 `caseId` 定位案件；申请和财务交易均使用 `requestType` 与 `requestId` 打开对应记录抽屉，旧财务链接继续兼容 `tab=finance` 和 `receiptId`。阶段和申请的 `bizId` 均不能作为案件 ID。审核或确认后刷新原页面任务、申请记录和相关计数。

发票分配退回后的主办律师调整事项使用 `stageCode=invoice_allocation_adjustment`、`status=pending`、`requestType=invoice`，`requestId` 为原发票申请 ID。从待办或消息打开原申请详情后，依据 `canResubmitAllocation` 展示调整分配及重新提交入口。重提后结束本轮调整待办和消息动作。

主管仍需具备 `case:view` 或 `case:edit`。风控主管可查看当前租户待审案件及本人已审核、已填写意见的案件；财务主管按当前租户角色名称“财务主管”识别，可查看本租户案件并维护财务意见。`reject` 必须填写退回意见；通过未填写意见时保存为“同意”。两类意见不能由另一类主管角色代填。

收案保存请求示例：

```json
{
  "caseId": "案件ID",
  "revision": 1,
  "caseInfo": {
    "litigationStages": ["first_instance"],
    "legalAid": false,
    "overseasLegalService": false,
    "courtName": "审理法院",
    "caseDescription": "案件情况说明"
  },
  "clientInfo": {
    "clientPartyId": "本案委托人主体ID",
    "phone": "13800000000",
    "email": "",
    "address": "联系地址"
  },
  "feeInfo": {
    "feeMethod": "one_time",
    "targetAmount": 10000.00,
    "cumulativeReceivable": 5000.00,
    "supplement": ""
  }
}
```

委托阶段编码按法律程序顺序包括 `pre_litigation_preservation`、`arbitration`、`jurisdiction_objection`、`first_instance`、`second_instance`、`protest`、`retrial`、`litigation_preservation`、`execution`、`execution_objection`、`civil_supervision`、`special_procedure`。收费方式编码包括 `one_time`、`annual`、`installment`、`hourly`、`per_item`、`risk_agency`（风险代理）、`semi_risk_agency`（半风险代理）、`other`。金额均为非负数，最多两位小数。收案的 `caseInfo.overseasCountries` 为最多 500 字的选填国家/地区文本，仅 `overseasLegalService=true` 时保存，选择非涉外时清空。

`/case/page` 的 `scope` 可取 `all`、`mine`、办理人员角色（主办、协办、律助、业务员）、`public` 或 `history`。`mine` 汇总当前用户在本租户中作为主办、协办、律助或业务员参与的有效案件，工作台指标和案件列表使用同一口径。快捷阶段筛选使用 `currentStage`，允许 `intake`（成案审核）、`contract`（合同审核）、`closing`（结案审核）或 `archive`（卷宗归档）；按案件当前阶段过滤，旧记录优先使用有效的 `current_stage`，缺失或历史状态值按案件状态归一到对应阶段。该筛选与案件状态 `caseStatus/caseStatuses` 相互独立，可同时使用。`sortBy` 为 `created`、`updated`、`receivable`（应收金额）、`received`（已收金额），`ascending` 控制方向，同值按案件 ID 稳定排序。金额按财务详情口径：应收优先财务汇总，再回退收案累计应收/标的金额；已收来自财务汇总，无汇总为 0，待确认收款不计入。关键词同时模糊查案件名称、案件流水号、案件编号及委托人。`typeCounts` 应用与当前列表相同的权限及高级筛选，但在 `caseType` 类型筛选之前统计；分页总数则包含类型条件。

高级筛选参数可组合，条件之间为 AND，同一多选条件内为 OR，空数组不限制。原 `sourceType`、`caseStatus` 单值参数保留兼容，若与新多选同时传入则共同生效。

| 参数 | 查询含义 |
| --- | --- |
| `sourceTypes`、`caseStatuses` | 案件来源和当前业务状态多选，校验稳定编码。状态选项为 `draft`、`risk_review`、`intake_rejected`、`intake_approved`、`contract_pending`、`contract_approved`、`contract_rejected`、`contract_changing`、`contract_terminating`、`contract_effective`、`contract_terminated`、`close_risk_pending`、`close_rejected`、`closed_unarchived`、`archived`、`canceled`；旧版兼容状态 `processing`、`closing`、`close_finance_pending`、`archive_pending` 仅用于读取旧记录，不作为高级筛选选项。 |
| `currentStage` | 案件当前阶段：`intake`（成案审核）、`contract`（合同审核）、`closing`（结案审核）、`archive`（卷宗归档）；与业务状态独立筛选。 |
| `caseSerialNo`、`caseTitle`、`caseNo` | 分别模糊查案件流水号、案件名称、案件编号。 |
| `entrustingName`、`opponentName`、`interestedPartyName`、`criminalSuspectName` | 分角色模糊查委托人、利益相对方、利害关系人、犯罪嫌疑人姓名；仅有效本案当事人关系。 |
| `overseasCountries`、`caseDescription` | 模糊查收案国家/地区及案件陈述。 |
| `leadLawyerIds`、`coLawyerIds`、`legalAssistantIds` | 按本案主办/协办/律助人员 ID 精准匹配，不能以同名人员替代；页面单选，接口使用 ID 数组。 |
| `feeMethod` | 八种收费方式中选择一种。 |
| `legalAid`、`internalProject` | 可空布尔；未传为全部，`false` 仅命中明确填“否”的记录，NULL 未填不算否。 |
| `bidStatus` | `won`（已中标）、`bidding`（竞标中）、`lost`（未中标），未传为全部。 |

所有模糊条件均去除输入首尾空白，并按字面包含匹配；`%`、`_`、`!` 等输入不能扩大为通配查询。输入作为参数绑定，不拼接为 SQL。

| 日期范围参数 | 真实时间来源 |
| --- | --- |
| `receivedFrom`、`receivedTo` | 收案资料首次保存时间 `case_intake_info.create_time`，与详情的收案时间一致。 |
| `reviewedFrom`、`reviewedTo` | 最新成案审核阶段的 `reviewed_at`，包含通过和退回。 |
| `closureAppliedFrom`、`closureAppliedTo` | 最新结案阶段的 `submitted_at`。 |
| `closureApprovedFrom`、`closureApprovedTo` | 最新结案阶段已通过时的 `reviewed_at`；旧轮通过不能使新轮待审/退回记录命中。 |
| `contractEffectiveFrom`、`contractEffectiveTo` | 有效正式合同中状态为已生效/已解除的最新真实 `effective_at`，不含待审或退回合同。 |

日期使用 `YYYY-MM-DD`，允许单边，开始日期不得晚于结束日期，按上海业务时间查询 `[开始日00:00,结束日次日00:00)`。无对应真实时间的案件不命中日期条件，不以更新时间、归档日期或创建日期代填。

列表记录增加 `opponentNames`、`interestedPartyNames`、`criminalSuspectNames`、`caseDescription`、`receivedAt`、`tenantName`、`stages`（四阶段最新状态）及排序使用的金额摘要。姓名、陈述、分所和阶段按当前页批量读取，不逐案调用详情，不返回客户证件、电话等敏感原文。

草稿主要字段如下。`caseType` 为 `criminal`、`civil`、`administrative`、`arbitration`、`non_litigation`、`legal_adviser` 或 `bid_entry`。`sourceType` 为 `personal` 或 `public`。公共案源须提供 `sourceDepartId`、`marketDepartId`。`members` 使用 `userId`、`relationType`，角色编码为 `lead_lawyer`、`co_lawyer`、`legal_assistant`、`business_manager`、`source_provider`。`parties` 使用 `relationType`、`partyType`、`partyName` 和按主体类型适用的证件字段。更新时须携带最新 `revision`，避免覆盖并发修改。

新建草稿时，服务端将当前登录人设为唯一的 `lead_lawyer`。客户端可在 `members` 中省略该角色，传入的主办律师条目会被忽略。

草稿另可选填 `bidStatus`（`won/bidding/lost`）和 `internalProject`（是否内核项目，手工选择）。未填写为 NULL，支持草稿中修改和清空，不将投标入库类型或风控结果推定为这两个字段。案件列表和详情返回同名字段。

案件编号按当前租户、案件类型和年份独立递增，格式为 `【yyyy】粤敬德<类型>字第0001号`。编号由服务端生成，不接受客户端提交的编号。逻辑删除不回收流水。类型字样依次为民事“民”、刑事“刑”、行政“行政”、仲裁“仲裁”、非诉“非诉”、法律顾问“咨询”、投标入库“投标入库”。

案件列表、详情与保存结果的案件记录另返回只读 `caseSerialNo`，格式为 `N` + 两位年份 + 两位月份 + 三位流水，例如 `N2612001`。首次保存时按当前租户、上海自然月跨案件类型递增，不替代 `caseNo`。新建表单自动生成提示，保存后只读回显；请求结构不接受流水号修改。月度流水达到 999 后返回业务校验错误，删除不回收。

案件名称由服务端生成并忽略请求中的 `caseTitle`：刑事案件使用 `犯罪嫌疑人涉嫌“案由”`，民事案件使用 `委托人名称与利益相对方名称案由案`，行政、仲裁案件使用 `委托人名称与利益相对方名称案由`，法律顾问案件使用 `委托人名称法律顾问`；非诉和投标入库将必填 `projectName` 同时作为案件名称，前端隐藏案件名称输入。刑事、民事、行政、仲裁必须选择本租户启用案由，非诉必须选择项目类型。草稿保存时所有案件必须至少有一名委托人和一名利益相对方，刑事案件还必须有一名犯罪嫌疑人。个人当事人选择身份证证件类型且填写号码时，手工录入和 Excel 导入均校验省级地址码和出生日期，拒绝未来日期，18 位号码还须通过校验位检查，兼容 15 位旧号码；号码未填写或证件类型为“其他”时不按身份证规则校验。编辑时切换证件类型且未填写新号码，会清除旧号码。个人委托人开票必须填写通过相同校验的身份证号，机构开票填写税务登记号。

## 合同

| 方法与路径 | 请求体 | 说明 |
| --- | --- | --- |
| `POST /case/contract/detail` | `{ "id": "案件ID" }` | 查询正式合同及当前用户可执行的操作。需案件查询或编辑权限，并通过案件可见范围校验。 |
| `POST /case/contract/upload` | `multipart/form-data`，字段 `caseId`、`revision`、`contractType`、`file` | 仅当前租户 `fengkong` 风控主管可在合同待审时上传，`contractType=formal`。文件须为非空 PDF，最大 20 MB，服务端校验后缀、MIME 和文件内容。重传覆盖本轮已有正式合同。 |
| `POST /case/contract/submit` | `{ "caseId": "案件ID", "revision": 3 }` | 主办律师在 `contract_rejected` 或升级前的 `intake_approved` 状态下提交合同审核。创建新一轮合同阶段，将案件置为 `contract_pending`，并向风控主管推送待办。 |
| `POST /case/contract/approve` | `{ "caseId": "案件ID", "revision": 3, "comment": "审核意见" }` | 风控主管确认合同通过。`comment` 可选，最多 2000 字。当前轮须有有效的正式 PDF 合同。通过后合同生效，案件进入 `caseStatus=contract_effective`、`currentStage=closing`。 |
| `POST /case/contract/reject` | `{ "caseId": "案件ID", "revision": 3, "comment": "退回原因" }` | 风控主管在详情右上角退回当前待审合同，需现有案件查询或编辑权限；无需先上传正式合同。`comment` 必填，trim 后非空且最多 2000 字。本轮阶段及合同标记为 `rejected`，案件变为 `contract_rejected`、`currentStage=contract`，结束本轮共享待办并记录审核人、时间及退回原因。 |

五个接口均返回 `CaseContractDetail`，含 `caseId`、`revision`、`formalContracts`、`canSubmit`、`canUploadFormal`、`canApprove` 和 `canReject`。`canSubmit` 供具备案件编辑权限的主办律师在合同退回或历史成案已通过时发起审核。`canReject` 要求当前用户为有案件访问权限的本租户风控主管，且存在有效合同待审阶段。正式合同列表包括历史审核轮，文件项含 `id`、`fileId`、`fileName`、`fileNo`、`fileSize`、`contentType`、`applicantName`、`appliedAt`、`contractStatus`、`contractType` 和 `contractVersion`。已生效正式合同的获取权限见合同申请接口。

上传、提交、通过和退回均使用最新 `revision`。覆盖正式合同时仅软删本轮旧合同记录并解除其案件文件关联，保留共享文件对象和历史审核轮。历史待审正式文件如为其他格式，须先重传 PDF 再确认通过。

## 案由与非诉项目类型

| 方法与路径 | 请求体 | 说明 |
| --- | --- | --- |
| `POST /case/cause/list` | `{ "category": "civil" }` | 查询当前租户的扁平节点。省略 `category` 时按授权返回可读分类。案件查询或编辑权限可读取办案选项。 |
| `POST /case/cause/save` | `{ "id": null, "parentId": "0", "causeCode": "C001", "causeName": "合同纠纷", "causeCategory": "civil", "status": "enabled", "sortOrder": 10 }` | 需对应目录编辑权限，校验父级、循环和层级。案由与项目类型之间禁止转换。 |
| `POST /case/cause/delete` | `{ "id": "节点ID" }` | 按节点实际所属目录校验编辑权限，仅删除没有子节点和案件引用的节点。 |

`causeCategory` 为 `criminal`、`civil`、`administrative`、`arbitration` 或 `non_litigation_project`；`status` 为 `enabled` 或 `disabled`。

## 附件和当事人导入

| 方法与路径 | 请求体 | 说明 |
| --- | --- | --- |
| `POST /case/file/upload` | `multipart/form-data`，字段 `caseId`、`file`、`bizPurpose` | 上传并绑定案件附件。原用途为 `conflict_waiver`、`contract`、`party_import`、`other`；新增结案用途见下表。实际 `biz_type` 和 `biz_id` 由后端设置。 |
| `POST /case/file/list` | `{ "id": "案件ID" }` | 查询附件、用途、上传人账号 `createBy` 与上传时间 `createTime`。 |
| `POST /case/file/unbind` | `{ "id": "文件关系ID" }` | 逻辑删除附件关系。 |
| `GET /case/file/download/{fileId}` | 路径参数 `fileId` | 资源型下载接口。后端检查文件仍关联案件，并至少有一个当前用户可访问的案件关联。 |
| `POST /case/parties/import` | `multipart/form-data`，字段 `caseId`、`revision`、`file` | 校验模板和全部行后，在同一事务追加，最多 1000 行、文件不超过 5 MB。 |
| `GET /case/parties/template` | 无 | 下载不含业务数据的 Excel 模板。 |

上传复用 `ISysFilesService`，案件文件使用 `sys_file_relation.biz_type=case`。文档中心不可直接编辑或删除案件附件。

案件附件上传和列表返回只读 `fileNo`；合同详情的 `formalContracts` 文件也返回 `fileNo`。服务端格式为前缀 + `caseSerialNo` + 三位流水：合同 `HT`、全部六类结案附件 `JA`、其他附件 `FJ`，各前缀在本案内独立递增、上限 999，覆盖或移除后不复用。示例为 `HTN2612001001`、`JAN2612001001`、`FJN2612001001`。结案中引用正式合同保留原 `HT` 号码；文件名称不变，上传请求不接收编号字段。当事人导入不保存附件，不分配文件号。

| 结案用途 `bizPurpose` | 显示分类 |
| --- | --- |
| `closure_fee_receipt` | 收费凭证 |
| `closure_main_material` | 案件主要材料 |
| `closure_result_document` | 案件结果文书 |
| `closure_report` | 结案报告 |
| `closure_form` | 结案呈批表 |
| `closure_other` | 其他结案文档 |

结案文件单个不超过 20 MB，允许每类多份。上传和移除需 `case:edit` 及本案办理人员或当前租户管理员身份，并在允许维护结案资料的状态执行；服务端能力为权威，审核中及已结案/归档状态只读。移除只解除当前案件附件关系，保留文件对象及其他关联。

## 办案记录

| 方法与路径 | 请求 | 返回与规则 |
| --- | --- | --- |
| `POST /case/work-record/list` | JSON `{ "id": "案件ID" }` | `{caseId,canAdd,records}`；工作日期、创建时间倒序。需案件可见及 `case:view` 或 `case:edit`。 |
| `POST /case/work-record/save` | `multipart/form-data`；`data` 为 `application/json` 部分：`{id?,caseId,workDate,content,revision?,retainedRelationIds:[]}`；`files` 为可选的重复文件部分 | 返回单条记录；新建不传 `id`，编辑必须传记录独立版本 `revision`。工作日期 `YYYY-MM-DD`，内容 trim 后必填、最多5000字。 |
| `POST /case/work-record/delete` | JSON `{ "id": "办案记录ID", "revision": 0 }` | 软删除本人记录并解绑其材料；不删除共享文件对象、不回退编号。 |

记录字段为 `id/caseId/workDate/content/creatorUserId/creatorName/revision/materials/canEdit/canDelete`；创建人用户ID和姓名由服务端记录。`materials` 沿用 `FileUploadVO`，含 `relationId/fileId/fileName/fileNo/fileSize`（`fileSize` 单位KB），下载沿用资源型 `GET /case/file/download/{fileId}` 的案件访问校验。服务端为能力字段及写入权限的唯一依据：只有本案主办律师且拥有 `case:edit` 才可新增；编辑和删除还必须是创建本人。移出主办关系后只读，管理员、协办律师、律助、业务员及仅为草稿录入人均无隐含写权；所有接口均强制当前租户和案件可见范围。没有额外案件状态限制。

新附件仅随保存一起上传；允许 `pdf/doc/docx/xls/xlsx/png/jpg/jpeg`，每个文件非空且不超过10MB，同时校验后缀、MIME和系统文件规则。总请求受系统 multipart 60MB 限制。编辑时 `retainedRelationIds` 明确列出保留的旧材料；必须属于本条记录且仍为本租户本案有效关联，不能使用其他记录材料。省略或空数组即移除全部旧材料。

材料复用 `sys_file_relation`，`biz_type=case`、`biz_id=案件ID`、`biz_purpose=work_record`，复用案件 FJ 编号与既有案件业务文档 Provider。`case_work_record.file_relation_ids` 仅保存该记录的关联ID数组，不另建文件元数据或存储表。普通案件附件上传和解绑接口禁止维护该用途，文档中心及通用文件接口继续禁止改动业务附件。列表批量查询案件材料后组装各条记录，避免逐条请求。办案记录保存与删除使用独立版本并锁定案件以串行写入，不推进案件 `revision`；操作日志类型为 `work_record_create/work_record_edit/work_record_delete`，仅记录标识、工作日期及版本快照。

已有部署执行 `sql/case_work_record_upgrade.sql`（仅新表及用途注释，无业务数据迁移），新库案件 DDL 已同步包含该表。

材料上传、记录和操作日志共用事务：保存后审计失败或后续文件上传失败时，数据库回滚且通用文件服务通过事务回调清理本次已上传的对象；正常提交保留对象，原有共享文件不参与清理。对象存储暂时不可用导致的清理失败不覆盖原始保存异常。

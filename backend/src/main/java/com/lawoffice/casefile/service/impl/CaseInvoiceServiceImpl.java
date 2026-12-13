package com.lawoffice.casefile.service.impl;

import com.lawoffice.util.IdentityCardUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.lawoffice.casefile.constant.CaseApplicationRules;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.entity.CaseBusinessAction;
import com.lawoffice.casefile.entity.CaseContract;
import com.lawoffice.casefile.entity.CaseInvoice;
import com.lawoffice.casefile.entity.CaseInvoiceAllocation;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.mapper.CaseBusinessActionMapper;
import com.lawoffice.casefile.mapper.CaseContractMapper;
import com.lawoffice.casefile.mapper.CaseInvoiceAllocationMapper;
import com.lawoffice.casefile.mapper.CaseInvoiceMapper;
import com.lawoffice.casefile.mapper.CaseRecordMapper;
import com.lawoffice.casefile.req.CaseInvoiceRequest;
import com.lawoffice.casefile.req.CaseInvoiceAddressRequest;
import com.lawoffice.casefile.service.ICaseAccessService;
import com.lawoffice.casefile.service.ICaseApplicationNotificationService;
import com.lawoffice.casefile.service.ICaseInvoiceService;
import com.lawoffice.casefile.service.ICaseInvoiceReceiptService;
import com.lawoffice.casefile.service.ICaseNumberService;
import com.lawoffice.casefile.service.ICaseReviewAccessService;
import com.lawoffice.casefile.service.ICaseUserAddressService;
import com.lawoffice.casefile.vo.CaseInvoiceOptionsVO;
import com.lawoffice.casefile.vo.CaseInvoiceVO;
import com.lawoffice.casefile.vo.CaseInvoiceReviewOptionsVO;
import com.lawoffice.casefile.vo.CaseInvoiceAddressVO;
import com.lawoffice.casefile.vo.CaseInvoiceAllocationVO;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.system.service.IUserService;
import com.lawoffice.system.service.ISysConfigService;
import com.lawoffice.system.service.ISysFilesService;
import com.lawoffice.system.req.FileUploadReq;
import com.lawoffice.system.vo.FileUploadVO;
import com.lawoffice.util.EntityFillUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.math.RoundingMode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class CaseInvoiceServiceImpl implements ICaseInvoiceService {
    private static final long MAX_INVOICE_FILE_SIZE = 20L * 1024 * 1024;
    private static final Set<String> INVOICE_FILE_EXTENSIONS = Set.of("pdf", "png", "jpg", "jpeg");
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100.0000");
    private static final Set<String> APPLY_STATUSES = Set.of(
            CaseRules.CONTRACT_APPROVED, CaseRules.CONTRACT_EFFECTIVE, CaseRules.CONTRACT_TERMINATED,
            CaseRules.CLOSING, CaseRules.CLOSE_REJECTED);
    private final ICaseAccessService access;
    private final ICaseReviewAccessService reviewers;
    private final IUserService users;
    private final ICaseUserAddressService addressBook;
    private final CaseInvoiceMapper invoices;
    private final CaseContractMapper contracts;
    private final CaseInvoiceAllocationMapper allocationMapper;
    private final CaseRecordMapper records;
    private final CaseBusinessActionMapper actions;
    private final JdbcTemplate jdbc;
    private final ICaseApplicationNotificationService notifications;
    private final ISysFilesService files;
    private final ICaseNumberService numbers;
    private final ICaseInvoiceReceiptService receipts;
    private final ISysConfigService configs;

    @Override
    @Transactional(readOnly=true)
    public CaseInvoiceOptionsVO options(String caseId, RequestContext context) {
        CaseRecord row = access.require(caseId, context, false, null);
        requireCanApply(row, context);
        var result = new CaseInvoiceOptionsVO();
        result.setCaseId(row.getId());
        result.setCaseTitle(row.getCaseTitle());
        result.setRevision(row.getRevision());
        result.setCurrentUserId(context.getUserId());
        result.setParties(jdbc.query("""
                SELECT p.id,p.party_name,p.party_type,p.id_no,p.unified_social_credit_code
                FROM case_party p JOIN case_party_relation r ON r.party_id=p.id AND r.tenant_id=p.tenant_id
                  AND r.case_id=p.case_id AND r.delete_flag=0 AND r.relation_type='entrusting'
                WHERE p.tenant_id=? AND p.case_id=? AND p.delete_flag=0 ORDER BY r.sort_order,p.id
                """, (rs, index) -> {
            var party = new CaseInvoiceOptionsVO.Party();
            party.setId(rs.getString("id"));
            party.setName(rs.getString("party_name"));
            party.setPartyType(rs.getString("party_type"));
            party.setIdentityNumber("person".equals(rs.getString("party_type"))
                    ? rs.getString("id_no") : rs.getString("unified_social_credit_code"));
            return party;
        }, context.getTenantId(), caseId));
        result.setAllocationMembers(jdbc.query("""
                SELECT r.user_id,r.relation_type,
                       COALESCE(NULLIF(r.user_name_snapshot,''),u.realname,u.username) AS member_name,u.phone
                FROM case_user_relation r
                JOIN sys_user u ON u.id=r.user_id AND u.delete_flag=0 AND u.status=1
                JOIN sys_user_tenant t ON t.user_id=u.id AND t.tenant_id=r.tenant_id
                  AND t.delete_flag=0 AND t.status='1'
                WHERE r.tenant_id=? AND r.case_id=? AND r.delete_flag=0
                  AND r.relation_type IN ('lead_lawyer','co_lawyer','legal_assistant')
                ORDER BY r.sort_order,r.id
                """, (rs, index) -> {
            var member = new CaseInvoiceOptionsVO.AllocationMember();
            member.setId(rs.getString("user_id"));
            member.setName(rs.getString("member_name"));
            member.setRelationType(rs.getString("relation_type"));
            member.setContact(rs.getString("phone"));
            return member;
        }, context.getTenantId(), caseId));
        result.setContracts(contracts.selectList(new LambdaQueryWrapper<CaseContract>()
                        .eq(CaseContract::getTenantId, context.getTenantId()).eq(CaseContract::getCaseId, caseId)
                        .eq(CaseContract::getContractType, "formal")
                        .in(CaseContract::getContractStatus, "approved", "effective", "terminated")
                        .eq(CaseContract::getDeleteFlag, 0).orderByDesc(CaseContract::getContractVersion))
                .stream().map(contract -> new CaseInvoiceOptionsVO.Contract(contract.getId(), contract.getContractName())).toList());
        result.setAddresses(addressBook.listForCurrentUser(context));
        result.setUnlinkedReceipts(receipts.available(caseId, context));
        return result;
    }

    @Override
    @Transactional(readOnly=true)
    public CaseInvoiceReviewOptionsVO reviewOptions(String invoiceId, RequestContext context) {
        CaseInvoice invoice = requireInvoice(invoiceId, context, false);
        access.require(invoice.getCaseId(), context, false, null);
        if (!reviewers.isFinanceManager(context)) throw new IllegalArgumentException("仅当前租户财务主管可查看发票审核选项");
        if (!CaseApplicationRules.PENDING.equals(invoice.getInvoiceStatus())) {
            throw new IllegalArgumentException("仅待审核发票可查询审核选项");
        }
        CaseInvoiceReviewOptionsVO result = new CaseInvoiceReviewOptionsVO();
        result.setContracts(contracts.selectList(new LambdaQueryWrapper<CaseContract>()
                        .eq(CaseContract::getTenantId, context.getTenantId()).eq(CaseContract::getCaseId, invoice.getCaseId())
                        .eq(CaseContract::getContractType, "formal")
                        .in(CaseContract::getContractStatus, "approved", "effective", "terminated")
                        .eq(CaseContract::getDeleteFlag, 0).orderByDesc(CaseContract::getContractVersion))
                .stream().map(contract -> new CaseInvoiceOptionsVO.Contract(contract.getId(), contract.getContractName())).toList());
        result.setUnlinkedReceipts(receipts.availableForInvoice(invoice.getCaseId(), invoice.getId(), context));
        result.setAddresses(addressBook.listForCurrentUser(context));
        return result;
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    public CaseInvoiceVO apply(CaseInvoiceRequest.Apply request, RequestContext context) {
        CaseRecord row = access.require(request.caseId(), context, true, request.revision());
        requireCanApply(row, context);
        validate(request, row);
        var party = jdbc.query("""
                SELECT p.party_name,p.party_type,p.id_no,p.unified_social_credit_code
                FROM case_party p JOIN case_party_relation r ON r.party_id=p.id AND r.tenant_id=p.tenant_id
                  AND r.case_id=p.case_id AND r.delete_flag=0 AND r.relation_type='entrusting'
                WHERE p.id=? AND p.tenant_id=? AND p.case_id=? AND p.delete_flag=0
                """, rs -> rs.next() ? new PartyIdentity(rs.getString("party_name"), rs.getString("party_type"),
                rs.getString("id_no"), rs.getString("unified_social_credit_code")) : null,
                request.partyId(), context.getTenantId(), request.caseId());
        if (party == null) throw new IllegalArgumentException("请选择本案有效的委托人");
        if ("person".equals(party.type()) && !IdentityCardUtils.isValid(request.identityNumber())) {
            throw new IllegalArgumentException("身份证号码格式不正确");
        }
        Integer serviceItemCount = jdbc.queryForObject("""
                SELECT COUNT(*) FROM sys_dict d JOIN sys_dict_item i ON i.dict_id=d.id AND i.tenant_id=d.tenant_id
                WHERE d.tenant_id=? AND d.dict_code='case_invoice_service_item' AND d.delete_flag=0
                  AND i.item_value=? AND i.status=1 AND i.delete_flag=0
                """, Integer.class, context.getTenantId(), request.serviceItem());
        if (serviceItemCount == null || serviceItemCount == 0) throw new IllegalArgumentException("请选择有效的服务项目");
        if (StringUtils.hasText(request.contractId()) && contracts.selectCount(new LambdaQueryWrapper<CaseContract>()
                .eq(CaseContract::getId, request.contractId()).eq(CaseContract::getTenantId, context.getTenantId())
                .eq(CaseContract::getCaseId, request.caseId()).eq(CaseContract::getContractType, "formal")
                .in(CaseContract::getContractStatus, "approved", "effective", "terminated")
                .eq(CaseContract::getDeleteFlag, 0)) == 0) {
            throw new IllegalArgumentException("关联合同不属于本案或已失效");
        }
        var invoice = new CaseInvoice();
        invoice.setId(IdWorker.getIdStr());
        invoice.setTenantId(context.getTenantId());
        invoice.setCaseId(row.getId());
        invoice.setPaid(request.paid());
        BigDecimal selectedReceiptAmount = receipts.select(invoice, request.receiptIds(), context);
        BigDecimal invoiceAmount = request.receiptIds() == null || request.receiptIds().isEmpty()
                ? request.amount() : selectedReceiptAmount;
        List<CaseInvoiceAllocation> allocations = buildAllocations(request.caseId(), request.allocationMode(),
                request.allocations(), context, invoiceAmount);
        invoice.setPartyId(request.partyId());
        invoice.setInvoiceTitle(party.name());
        invoice.setIdentityNumber(request.identityNumber().trim());
        invoice.setGeneralTaxpayer(request.generalTaxpayer());
        invoice.setInvoiceType(Boolean.TRUE.equals(request.generalTaxpayer()) ? "special" : "normal");
        invoice.setContactAddress(trim(request.contactAddress()));
        invoice.setContactPhone(trim(request.contactPhone()));
        invoice.setInvoiceAmount(invoiceAmount);
        invoice.setAllocationMode(request.allocationMode());
        invoice.setServiceItem(trim(request.serviceItem()));
        invoice.setQuantity(request.quantity());
        invoice.setUnit(trim(request.unit()));
        invoice.setSpecification(trim(request.specification()));
        invoice.setPaid(request.paid());
        invoice.setPayer(Boolean.TRUE.equals(request.paid()) ? trim(request.payer()) : null);
        invoice.setPaidAt(Boolean.TRUE.equals(request.paid()) ? request.paidAt() : null);
        invoice.setEmail(trim(request.email()));
        invoice.setContractId(trim(request.contractId()));
        invoice.setCollectionMethod(request.collectionMethod());
        invoice.setPickupLocation("pickup".equals(request.collectionMethod()) ? trim(request.pickupLocation()) : null);
        if ("courier".equals(request.collectionMethod())) {
            invoice.setRecipientName(trim(request.recipientName()));
            invoice.setRecipientPhone(trim(request.recipientPhone()));
            invoice.setProvince(trim(request.province()));
            invoice.setCity(trim(request.city()));
            invoice.setDistrict(trim(request.district()));
            invoice.setDetailAddress(trim(request.detailAddress()));
            invoice.setPostalCode(trim(request.postalCode()));
        }
        invoice.setInvoiceStatus(CaseApplicationRules.PENDING);
        invoice.setRevision(0L);
        invoice.setApplicantUserId(context.getUserId());
        invoice.setApplicantName(reviewers.operatorName(context));
        invoice.setAppliedAt(LocalDateTime.now());
        invoice.setRemark(trim(request.remark()));
        invoice.setFinanceRemark(trim(request.financeRemark()));
        EntityFillUtils.fillAuditFields(invoice, context, true);
        invoices.insert(invoice);
        saveAllocationsAndNotify(row, invoice, allocations, context);

        var action = new CaseBusinessAction();
        action.setId(IdWorker.getIdStr());
        action.setTenantId(context.getTenantId());
        action.setCaseId(row.getId());
        action.setStageCode(CaseRules.STAGE_CLOSING);
        action.setActionCode(CaseRules.ACTION_INVOICE_APPLY);
        action.setActionStatus("submitted");
        action.setRelatedType("invoice");
        action.setRelatedId(invoice.getId());
        action.setOperatorUserId(context.getUserId());
        action.setOperatorName(invoice.getApplicantName());
        action.setOperatedAt(invoice.getAppliedAt());
        action.setRemark("申请开票：" + invoice.getInvoiceTitle() + "，金额：" + invoice.getInvoiceAmount());
        EntityFillUtils.fillAuditFields(action, context, true);
        actions.insert(action);

        updateCaseRevision(row, context);
        return detailVO(invoice, row, context);
    }

    @Override
    @Transactional(readOnly=true)
    public List<CaseInvoiceVO> list(String caseId, RequestContext context) {
        CaseRecord row = access.require(caseId, context, false, null);
        List<CaseInvoice> rows = invoices.selectList(new LambdaQueryWrapper<CaseInvoice>()
                .eq(CaseInvoice::getTenantId, context.getTenantId()).eq(CaseInvoice::getCaseId, caseId)
                .eq(CaseInvoice::getDeleteFlag, 0).orderByDesc(CaseInvoice::getAppliedAt));
        List<String> invoiceIds = rows.stream().map(CaseInvoice::getId).toList();
        Map<String, List<CaseInvoiceAllocationVO>> allocations = allocationVOs(invoiceIds, caseId, context);
        Map<String, BigDecimal> receivedAmounts = receivedAmounts(invoiceIds, caseId, context);
        boolean finance = reviewers.isFinanceManager(context);
        Map<String, FileUploadVO> invoiceFiles = visibleInvoiceFiles(row, context);
        boolean canAdjustAllocations = rows.stream()
                .anyMatch(invoice -> CaseApplicationRules.REJECTED.equals(invoice.getInvoiceStatus()))
                && canAdjustAllocations(row, context);
        return rows.stream().map(invoice -> {
            var result = toVO(invoice);
            result.setCanEditIssueInfo(canEditIssueInfo(invoice, finance)
                    && !CaseRules.CANCELED.equals(row.getCaseStatus()));
            result.setAllocations(allocations.getOrDefault(invoice.getId(), List.of()));
            if (!CaseApplicationRules.PENDING.equals(invoice.getInvoiceStatus())) {
                result.getAllocations().forEach(allocation -> allocation.setCanConfirm(false));
            }
            result.setCanResubmitAllocation(canResubmitAllocation(invoice, result.getAllocations(), canAdjustAllocations));
            result.setReceivableAmount(invoice.getInvoiceAmount());
            result.setReceivedAmount(receivedAmounts.getOrDefault(invoice.getId(), BigDecimal.ZERO.setScale(2)));
            setInvoiceFileDetails(result, invoice, invoiceFiles);
            result.setCanReview(canReview(invoice, row, finance));
            result.setCanRegisterPayment(canEditIssueInfo(invoice, finance)
                    && !CaseRules.CANCELED.equals(row.getCaseStatus())
                    && !CaseRules.isReadOnlyCaseStatus(row.getCaseStatus()));
            return result;
        }).toList();
    }

    @Override
    @Transactional(readOnly=true)
    public CaseInvoiceVO detail(String id, RequestContext context) {
        CaseInvoice invoice=requireInvoice(id,context,false);
        CaseRecord row=access.require(invoice.getCaseId(),context,false,null);
        return detailVO(invoice,row,context);
    }

    @Override
    @Transactional(readOnly=true)
    public FileUploadVO requireDownload(String id, RequestContext context) {
        CaseInvoice invoice = requireInvoice(id, context, false);
        CaseRecord row = access.require(invoice.getCaseId(), context, false, null);
        if (!CaseApplicationRules.APPROVED.equals(invoice.getInvoiceStatus())
                && !CaseApplicationRules.INVOICE_ISSUED.equals(invoice.getInvoiceStatus())) {
            throw new IllegalArgumentException("发票审核通过后才可下载");
        }
        if (!canViewInvoiceFile(row, context)) throw new IllegalArgumentException("仅主办律师和财务主管可下载发票");
        FileUploadVO file = invoiceFileMap(row.getId()).get(invoice.getFileRelationId());
        if (file == null) throw new IllegalArgumentException("发票文件不存在或已失效");
        return file;
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    public CaseInvoiceVO review(CaseInvoiceRequest.Review request, MultipartFile invoiceFile, RequestContext context) {
        CaseInvoice initial=requireInvoice(request.id(),context,false);
        // 同一案件的申请提交与审核使用相同的案件锁顺序，避免跨表反向加锁。
        CaseRecord row=access.require(initial.getCaseId(),context,true,null);
        if (!reviewers.isFinanceManager(context)) throw new IllegalArgumentException("仅当前租户财务主管可审核发票申请");
        if (CaseRules.CANCELED.equals(row.getCaseStatus())) throw new IllegalArgumentException("已作废案件不能审核发票申请");
        CaseInvoice invoice=requireInvoice(request.id(),context,true);
        if (!CaseApplicationRules.PENDING.equals(invoice.getInvoiceStatus())) throw new IllegalArgumentException("该发票申请已处理，请刷新后查看");
        if (!java.util.Objects.equals(invoice.getRevision(),request.revision())) throw new IllegalArgumentException("申请已更新，请刷新后重试");
        if (!"approve".equals(request.result()) && !"reject".equals(request.result())) throw new IllegalArgumentException("无效的审核结果");
        String comment=trim(request.comment());
        boolean rejected="reject".equals(request.result());
        String invoiceNumber = null;
        String ticketType = null;
        boolean supplementProvided = hasReviewSupplement(request);
        if (supplementProvided) supplementReviewInfo(invoice, request, context);
        if (!rejected) {
            validateCollectionInfo(invoice);
            invoice.setRetentionRatio(configs.getRetentionRatio(context.getTenantId()));
            invoiceNumber = normalizeInvoiceNumber(request.invoiceNumber());
            ticketType = normalizeTicketType(request.ticketType());
            if (request.issuedAt() == null) throw new IllegalArgumentException("请填写开票时间");
            requireUniqueInvoiceNumber(invoice, context, invoiceNumber);
            if (!allAllocationsAgreed(invoice, true)) {
                throw new IllegalArgumentException("发票分配人员尚未全部确认，不能审核通过");
            }
        }
        if (rejected && comment==null) throw new IllegalArgumentException("请填写退回原因");
        if (comment!=null && comment.length()>2000) throw new IllegalArgumentException("审核意见最多2000字");
        FileUploadVO uploadedInvoice = rejected ? null : uploadInvoiceFile(row, invoice, invoiceFile, context);
        String status=rejected ? CaseApplicationRules.REJECTED : CaseApplicationRules.INVOICE_ISSUED;
        LocalDateTime reviewedAt=LocalDateTime.now();
        String reviewerName=reviewers.operatorName(context);
        LambdaUpdateWrapper<CaseInvoice> update = new LambdaUpdateWrapper<CaseInvoice>()
                .eq(CaseInvoice::getId,invoice.getId()).eq(CaseInvoice::getTenantId,context.getTenantId())
                .eq(CaseInvoice::getCaseId,row.getId()).eq(CaseInvoice::getDeleteFlag,0)
                .eq(CaseInvoice::getInvoiceStatus,CaseApplicationRules.PENDING).eq(CaseInvoice::getRevision,request.revision())
                .set(CaseInvoice::getInvoiceStatus,status).set(CaseInvoice::getRevision,request.revision()+1)
                .set(CaseInvoice::getReviewerUserId,context.getUserId()).set(CaseInvoice::getReviewerName,reviewerName)
                .set(CaseInvoice::getReviewedAt,reviewedAt).set(CaseInvoice::getReviewComment,comment)
                .set(CaseInvoice::getUpdateBy,context.getUsername()).set(CaseInvoice::getUpdateTime,reviewedAt);
        if (!rejected) {
            update.set(CaseInvoice::getInvoiceNumber, invoiceNumber)
                    .set(CaseInvoice::getTicketType, ticketType)
                    .set(CaseInvoice::getIssuedAt, request.issuedAt())
                    .set(CaseInvoice::getFileRelationId, uploadedInvoice.getRelationId());
        }
        if (supplementProvided || !rejected) setReviewInfo(update, invoice);
        int updated;
        try {
            updated = invoices.update(null, update);
        } catch (DuplicateKeyException duplicate) {
            throw new IllegalArgumentException("该发票号码已被使用", duplicate);
        }
        if (updated!=1) throw new IllegalArgumentException("申请已更新，请刷新后重试");
        invoice.setInvoiceStatus(status); invoice.setRevision(request.revision()+1);
        invoice.setReviewerUserId(context.getUserId()); invoice.setReviewerName(reviewerName);
        invoice.setReviewedAt(reviewedAt); invoice.setReviewComment(comment);
        if (!rejected) {
            invoice.setInvoiceNumber(invoiceNumber);
            invoice.setTicketType(ticketType);
            invoice.setIssuedAt(request.issuedAt());
            invoice.setFileRelationId(uploadedInvoice.getRelationId());
            receipts.bindApproved(invoice, context);
            snapshotReserve(invoice, context);
        }
        saveReviewAction(row,invoice,rejected,context);
        notifications.complete(CaseApplicationRules.INVOICE_BIZ_TYPE,invoice.getId(),context);
        if (rejected) {
            allocationMapper.selectList(new LambdaQueryWrapper<CaseInvoiceAllocation>()
                    .eq(CaseInvoiceAllocation::getTenantId, context.getTenantId())
                    .eq(CaseInvoiceAllocation::getInvoiceId, invoice.getId())
                    .eq(CaseInvoiceAllocation::getConsentStatus, "pending")
                    .eq(CaseInvoiceAllocation::getDeleteFlag, 0))
                    .forEach(allocation -> notifications.completeAllocationConsent(allocation, context));
        }
        updateCaseRevision(row,context);
        return detailVO(invoice,row,context);
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    public CaseInvoiceVO updateIssueInfo(CaseInvoiceRequest.IssueInfo request, MultipartFile invoiceFile,
            RequestContext context) {
        CaseInvoice initial = requireInvoice(request.id(), context, false);
        CaseRecord row = access.require(initial.getCaseId(), context, true, null);
        if (!reviewers.isFinanceManager(context)) throw new IllegalArgumentException("仅当前租户财务主管可维护发票开票信息");
        if (CaseRules.CANCELED.equals(row.getCaseStatus())) throw new IllegalArgumentException("已作废案件不能维护发票开票信息");

        CaseInvoice invoice = requireInvoice(request.id(), context, true);
        if (!CaseApplicationRules.APPROVED.equals(invoice.getInvoiceStatus())
                && !CaseApplicationRules.INVOICE_ISSUED.equals(invoice.getInvoiceStatus())) {
            throw new IllegalArgumentException("仅审核通过或已开票的发票可以维护开票信息");
        }
        if (!java.util.Objects.equals(invoice.getRevision(), request.revision())) {
            throw new IllegalArgumentException("发票申请已更新，请刷新后重试");
        }

        String invoiceNumber = normalizeInvoiceNumber(request.invoiceNumber());
        String ticketType = normalizeTicketType(request.ticketType());
        requireUniqueInvoiceNumber(invoice, context, invoiceNumber);

        FileUploadVO uploaded = invoiceFile == null ? null : uploadInvoiceFile(row, invoice, invoiceFile, context);
        LocalDateTime updatedAt = LocalDateTime.now();
        var update = new LambdaUpdateWrapper<CaseInvoice>()
                .eq(CaseInvoice::getId, invoice.getId())
                .eq(CaseInvoice::getTenantId, context.getTenantId())
                .eq(CaseInvoice::getCaseId, row.getId())
                .eq(CaseInvoice::getDeleteFlag, 0)
                .in(CaseInvoice::getInvoiceStatus, CaseApplicationRules.APPROVED, CaseApplicationRules.INVOICE_ISSUED)
                .eq(CaseInvoice::getRevision, request.revision())
                .set(CaseInvoice::getInvoiceNumber, invoiceNumber)
                .set(CaseInvoice::getTicketType, ticketType)
                .set(CaseInvoice::getIssuedAt, request.issuedAt())
                .set(CaseInvoice::getInvoiceStatus, CaseApplicationRules.INVOICE_ISSUED)
                .set(CaseInvoice::getRevision, request.revision() + 1)
                .set(CaseInvoice::getUpdateBy, context.getUsername())
                .set(CaseInvoice::getUpdateTime, updatedAt);
        if (uploaded != null) update.set(CaseInvoice::getFileRelationId, uploaded.getRelationId());
        int updated;
        try {
            updated = invoices.update(null, update);
        } catch (DuplicateKeyException duplicate) {
            throw new IllegalArgumentException("该发票号码已被使用", duplicate);
        }
        if (updated != 1) throw new IllegalArgumentException("发票申请已更新，请刷新后重试");

        if (uploaded != null) {
            String previousRelationId = invoice.getFileRelationId();
            if (StringUtils.hasText(previousRelationId) && invoiceFileMap(row.getId()).containsKey(previousRelationId)) {
                files.unbindFile(context.getUsername(), previousRelationId);
            }
            invoice.setFileRelationId(uploaded.getRelationId());
        }
        invoice.setInvoiceNumber(invoiceNumber);
        invoice.setTicketType(ticketType);
        invoice.setIssuedAt(request.issuedAt());
        invoice.setInvoiceStatus(CaseApplicationRules.INVOICE_ISSUED);
        invoice.setRevision(request.revision() + 1);
        saveIssueInfoAction(row, invoice, context, updatedAt);
        updateCaseRevision(row, context);
        return detailVO(invoice, row, context);
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    public CaseInvoiceVO confirmAllocation(CaseInvoiceRequest.ConfirmAllocation request, RequestContext context) {
        // 先按分配记录定位案件，再按案件锁定顺序重新读取分配，避免绕过案件权限或并发确认。
        CaseInvoiceAllocation initial = allocationMapper.selectOne(new LambdaQueryWrapper<CaseInvoiceAllocation>()
                .eq(CaseInvoiceAllocation::getId, request.id())
                .eq(CaseInvoiceAllocation::getTenantId, context.getTenantId())
                .eq(CaseInvoiceAllocation::getDeleteFlag, 0));
        if (initial == null) throw new IllegalArgumentException("发票分配不存在或无权访问");
        CaseRecord row = access.require(initial.getCaseId(), context, true, null);
        CaseInvoice invoice = requireInvoice(initial.getInvoiceId(), context, true);
        if (!java.util.Objects.equals(invoice.getCaseId(), row.getId())) {
            throw new IllegalArgumentException("发票分配与案件不匹配");
        }
        if (!CaseApplicationRules.PENDING.equals(invoice.getInvoiceStatus())) {
            throw new IllegalArgumentException("发票申请已处理，不能继续确认分配");
        }
        CaseInvoiceAllocation allocation = allocationMapper.selectOne(new LambdaQueryWrapper<CaseInvoiceAllocation>()
                .eq(CaseInvoiceAllocation::getId, request.id())
                .eq(CaseInvoiceAllocation::getTenantId, context.getTenantId())
                .eq(CaseInvoiceAllocation::getCaseId, row.getId())
                .eq(CaseInvoiceAllocation::getInvoiceId, invoice.getId())
                .eq(CaseInvoiceAllocation::getDeleteFlag, 0)
                .last("FOR UPDATE"));
        if (allocation == null) throw new IllegalArgumentException("发票分配不存在或无权访问");
        if (!java.util.Objects.equals(allocation.getSubjectId(), context.getUserId())) {
            throw new IllegalArgumentException("仅分配给本人的发票分配可确认");
        }
        if (CaseRules.LEAD.equals(allocation.getSubjectType())) {
            throw new IllegalArgumentException("主办律师的发票分配自动确认");
        }
        if (!"pending".equals(allocation.getConsentStatus())) {
            throw new IllegalArgumentException("该发票分配已确认，请刷新后查看");
        }
        boolean rejected = "rejected".equals(request.result());
        if (!rejected && !"agreed".equals(request.result())) {
            throw new IllegalArgumentException("无效的确认结果");
        }
        String comment = trim(request.comment());
        if (rejected && comment == null) throw new IllegalArgumentException("请填写拒绝原因");
        if (comment != null && comment.length() > 1000) throw new IllegalArgumentException("确认意见最多1000字");
        LocalDateTime confirmedAt = LocalDateTime.now();
        allocation.setConsentStatus(request.result());
        allocation.setConsentAt(confirmedAt);
        allocation.setConsentComment(comment);
        allocation.setUpdateBy(context.getUsername());
        allocation.setUpdateTime(confirmedAt);
        if (allocationMapper.updateById(allocation) != 1) {
            throw new IllegalArgumentException("发票分配已更新，请刷新后重试");
        }
        notifications.completeAllocationConsent(allocation, context);
        var action = new CaseBusinessAction();
        action.setId(IdWorker.getIdStr());
        action.setTenantId(context.getTenantId());
        action.setCaseId(row.getId());
        action.setStageCode(CaseRules.STAGE_CLOSING);
        action.setActionCode("invoice_allocation_" + request.result());
        action.setActionStatus(request.result());
        action.setRelatedType("invoice_allocation");
        action.setRelatedId(allocation.getId());
        action.setOperatorUserId(context.getUserId());
        action.setOperatorName(reviewers.operatorName(context));
        action.setOperatedAt(confirmedAt);
        action.setRemark(comment);
        EntityFillUtils.fillAuditFields(action, context, true);
        actions.insert(action);
        if (rejected) {
            returnAllocationToLead(row, invoice, confirmedAt, context);
        } else if (allAllocationsAgreed(invoice, true)) {
            notifications.send(row, CaseApplicationRules.INVOICE_BIZ_TYPE, invoice.getId(), "发票申请审核", context);
        }
        updateCaseRevision(row, context);
        return detailVO(invoice, row, context);
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    public CaseInvoiceVO resubmitAllocation(CaseInvoiceRequest.ResubmitAllocation request, RequestContext context) {
        CaseInvoice initial = requireInvoice(request.id(), context, false);
        CaseRecord row = access.require(initial.getCaseId(), context, true, null);
        requireCanApply(row, context);
        CaseInvoice invoice = requireInvoice(request.id(), context, true);
        if (!request.revision().equals(invoice.getRevision())) {
            throw new IllegalArgumentException("发票申请已更新，请刷新后重试");
        }
        List<CaseInvoiceAllocation> previousAllocations = invoiceAllocations(invoice, true);
        if (!CaseApplicationRules.REJECTED.equals(invoice.getInvoiceStatus())
                || previousAllocations.stream().noneMatch(allocation -> "rejected".equals(allocation.getConsentStatus()))) {
            throw new IllegalArgumentException("仅分配异议退回的发票申请可调整后重新提交");
        }
        List<CaseInvoiceAllocation> allocations = buildAllocations(row.getId(), request.allocationMode(),
                request.allocations(), context, invoice.getInvoiceAmount());
        // 退回期间原收费可能已被其他发票占用，重新提交时必须再次校验金额及可用性。
        List<String> receiptIds = receipts.selected(invoice);
        BigDecimal selectedAmount = receipts.select(invoice, receiptIds, context);
        if (!receiptIds.isEmpty() && invoice.getInvoiceAmount().compareTo(selectedAmount) != 0) {
            throw new IllegalArgumentException("原申请所选收费金额已变化，请重新申请发票");
        }
        LocalDateTime submittedAt = LocalDateTime.now();
        for (CaseInvoiceAllocation previous : previousAllocations) {
            notifications.completeAllocationConsent(previous, context);
        }
        notifications.complete(CaseApplicationRules.INVOICE_BIZ_TYPE, invoice.getId(), context);
        allocationMapper.update(null, new LambdaUpdateWrapper<CaseInvoiceAllocation>()
                .eq(CaseInvoiceAllocation::getTenantId, context.getTenantId())
                .eq(CaseInvoiceAllocation::getCaseId, row.getId())
                .eq(CaseInvoiceAllocation::getInvoiceId, invoice.getId())
                .eq(CaseInvoiceAllocation::getDeleteFlag, 0)
                .set(CaseInvoiceAllocation::getDeleteFlag, 1)
                .set(CaseInvoiceAllocation::getDeleteBy, context.getUsername())
                .set(CaseInvoiceAllocation::getDeleteTime, submittedAt)
                .set(CaseInvoiceAllocation::getUpdateBy, context.getUsername())
                .set(CaseInvoiceAllocation::getUpdateTime, submittedAt));
        long previousRevision = invoice.getRevision();
        int updated = invoices.update(null, new LambdaUpdateWrapper<CaseInvoice>()
                .eq(CaseInvoice::getId, invoice.getId()).eq(CaseInvoice::getTenantId, context.getTenantId())
                .eq(CaseInvoice::getCaseId, row.getId()).eq(CaseInvoice::getDeleteFlag, 0)
                .eq(CaseInvoice::getInvoiceStatus, CaseApplicationRules.REJECTED)
                .eq(CaseInvoice::getRevision, previousRevision)
                .set(CaseInvoice::getInvoiceStatus, CaseApplicationRules.PENDING)
                .set(CaseInvoice::getAllocationMode, request.allocationMode())
                .set(CaseInvoice::getRevision, previousRevision + 1)
                .set(CaseInvoice::getUpdateBy, context.getUsername()).set(CaseInvoice::getUpdateTime, submittedAt));
        if (updated != 1) throw new IllegalArgumentException("发票申请已更新，请刷新后重试");
        invoice.setInvoiceStatus(CaseApplicationRules.PENDING);
        invoice.setAllocationMode(request.allocationMode());
        invoice.setRevision(previousRevision + 1);
        saveAllocationsAndNotify(row, invoice, allocations, context);
        var action = new CaseBusinessAction();
        action.setId(IdWorker.getIdStr());
        action.setTenantId(context.getTenantId());
        action.setCaseId(row.getId());
        action.setStageCode(CaseRules.STAGE_CLOSING);
        action.setActionCode(CaseApplicationRules.INVOICE_ALLOCATION_RESUBMIT);
        action.setActionStatus("submitted");
        action.setRelatedType("invoice");
        action.setRelatedId(invoice.getId());
        action.setOperatorUserId(context.getUserId());
        action.setOperatorName(reviewers.operatorName(context));
        action.setOperatedAt(submittedAt);
        action.setRemark("调整发票分配后重新提交");
        EntityFillUtils.fillAuditFields(action, context, true);
        actions.insert(action);
        updateCaseRevision(row, context);
        return detailVO(invoice, row, context);
    }

    /** 任一分配人有异议即结束整轮确认，并通知本案主办调整。 */
    private void returnAllocationToLead(CaseRecord row, CaseInvoice invoice, LocalDateTime rejectedAt,
                                         RequestContext context) {
        long previousRevision = invoice.getRevision();
        int updated = invoices.update(null, new LambdaUpdateWrapper<CaseInvoice>()
                .eq(CaseInvoice::getId, invoice.getId()).eq(CaseInvoice::getTenantId, context.getTenantId())
                .eq(CaseInvoice::getCaseId, row.getId()).eq(CaseInvoice::getDeleteFlag, 0)
                .eq(CaseInvoice::getInvoiceStatus, CaseApplicationRules.PENDING)
                .eq(CaseInvoice::getRevision, previousRevision)
                .set(CaseInvoice::getInvoiceStatus, CaseApplicationRules.REJECTED)
                .set(CaseInvoice::getRevision, previousRevision + 1)
                .set(CaseInvoice::getUpdateBy, context.getUsername()).set(CaseInvoice::getUpdateTime, rejectedAt));
        if (updated != 1) throw new IllegalArgumentException("发票申请已更新，请刷新后重试");
        invoice.setInvoiceStatus(CaseApplicationRules.REJECTED);
        invoice.setRevision(previousRevision + 1);
        for (CaseInvoiceAllocation allocation : invoiceAllocations(invoice, true)) {
            notifications.completeAllocationConsent(allocation, context);
        }
        notifications.complete(CaseApplicationRules.INVOICE_BIZ_TYPE, invoice.getId(), context);
        List<String> leads = jdbc.queryForList("""
                SELECT user_id FROM case_user_relation
                WHERE tenant_id=? AND case_id=? AND relation_type='lead_lawyer' AND delete_flag=0
                FOR SHARE
                """, String.class, context.getTenantId(), row.getId());
        if (leads.size() != 1) throw new IllegalArgumentException("案件缺少唯一有效主办律师");
        notifications.sendAllocationAdjustment(row, invoice.getId(), leads.get(0), context);
    }

    /** 每轮新建分配快照及确认消息，避免旧消息继续操作新的分配。 */
    private void saveAllocationsAndNotify(CaseRecord row, CaseInvoice invoice,
            List<CaseInvoiceAllocation> allocations, RequestContext context) {
        for (CaseInvoiceAllocation allocation : allocations) {
            allocation.setId(IdWorker.getIdStr());
            allocation.setTenantId(context.getTenantId());
            allocation.setCaseId(row.getId());
            allocation.setInvoiceId(invoice.getId());
            EntityFillUtils.fillAuditFields(allocation, context, true);
            allocationMapper.insert(allocation);
        }
        for (CaseInvoiceAllocation allocation : allocations) {
            if ("pending".equals(allocation.getConsentStatus())) {
                notifications.sendAllocationConsent(row, invoice.getId(), allocation, context);
            }
        }
        if (allocations.stream().allMatch(allocation -> "agreed".equals(allocation.getConsentStatus()))) {
            notifications.send(row, CaseApplicationRules.INVOICE_BIZ_TYPE, invoice.getId(), "发票申请审核", context);
        }
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    public CaseInvoiceAddressVO saveAddress(CaseInvoiceAddressRequest request, RequestContext context) {
        if (reviewers.isFinanceManager(context)) {
            return addressBook.saveForInvoiceReview(request, context);
        }
        CaseRecord row = access.require(request.caseId(), context, false, null);
        requireCanApply(row, context);
        return addressBook.saveForCurrentUser(request, context);
    }

    /** 发票审核与开票信息维护共用文件校验、案件附件存储及编号。 */
    private FileUploadVO uploadInvoiceFile(CaseRecord row, CaseInvoice invoice, MultipartFile file,
            RequestContext context) {
        if (file == null) {
            throw new IllegalArgumentException("审核通过时须上传不超过20MB的发票文件");
        }
        if (file.isEmpty() || file.getSize() > MAX_INVOICE_FILE_SIZE) {
            throw new IllegalArgumentException("发票文件不能为空且不能超过20MB");
        }
        String filename = file.getOriginalFilename();
        int extensionStart = filename == null ? -1 : filename.lastIndexOf('.');
        String extension = extensionStart < 0 ? "" : filename.substring(extensionStart + 1).toLowerCase();
        if (!INVOICE_FILE_EXTENSIONS.contains(extension)) {
            throw new IllegalArgumentException("发票文件仅支持PDF、PNG或JPG格式");
        }
        FileUploadReq request = new FileUploadReq();
        request.setBizType(CaseRules.BIZ_TYPE);
        request.setBizId(row.getId());
        request.setBizPurpose(CaseRules.INVOICE_FILE_PURPOSE);
        request.setDescription("发票申请" + invoice.getId());
        String fileNo = numbers.allocateFileNumber(row, CaseRules.INVOICE_FILE_PURPOSE);
        FileUploadVO uploaded = files.uploadFile(context.getUsername(), file, request);
        numbers.assignFileNumber(row, uploaded, fileNo);
        if (!StringUtils.hasText(uploaded.getRelationId())) {
            throw new IllegalStateException("发票文件关联创建失败");
        }
        return uploaded;
    }

    /** 文件访问元数据只包含当前案件有效的发票用途关联。 */
    private Map<String, FileUploadVO> invoiceFileMap(String caseId) {
        List<FileUploadVO> caseFiles = files.listFilesByBiz(CaseRules.BIZ_TYPE, caseId);
        if (caseFiles == null || caseFiles.isEmpty()) return Map.of();
        Map<String, FileUploadVO> result = new HashMap<>();
        for (FileUploadVO file : caseFiles) {
            if (CaseRules.INVOICE_FILE_PURPOSE.equals(file.getBizPurpose())
                    && StringUtils.hasText(file.getRelationId())) {
                result.put(file.getRelationId(), file);
            }
        }
        return result;
    }

    /** 本案主办律师和当前租户财务主管可读取电子发票附件。 */
    private boolean canViewInvoiceFile(CaseRecord row, RequestContext context) {
        if (reviewers.isFinanceManager(context)) return true;
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM case_user_relation
                WHERE tenant_id=? AND case_id=? AND user_id=? AND relation_type='lead_lawyer' AND delete_flag=0
                """, Integer.class, context.getTenantId(), row.getId(), context.getUserId());
        return count != null && count > 0;
    }

    /** 主办分配自动同意，兼容升级前主办仍为待确认的快照。 */
    private boolean allAllocationsAgreed(CaseInvoice invoice, boolean lock) {
        List<CaseInvoiceAllocation> allocations = invoiceAllocations(invoice, lock);
        return allocations != null && !allocations.isEmpty()
                && allocations.stream().allMatch(allocation -> CaseRules.LEAD.equals(allocation.getSubjectType())
                || "agreed".equals(allocation.getConsentStatus()));
    }

    /** 写路径在案件锁下使用当前读，避免沿用等待锁之前的旧分配快照。 */
    private List<CaseInvoiceAllocation> invoiceAllocations(CaseInvoice invoice, boolean lock) {
        var query = new LambdaQueryWrapper<CaseInvoiceAllocation>()
                .eq(CaseInvoiceAllocation::getTenantId, invoice.getTenantId())
                .eq(CaseInvoiceAllocation::getCaseId, invoice.getCaseId())
                .eq(CaseInvoiceAllocation::getInvoiceId, invoice.getId())
                .eq(CaseInvoiceAllocation::getDeleteFlag, 0);
        if (lock) query.last("FOR UPDATE");
        return allocationMapper.selectList(query);
    }

    /** 申请列表复用同一份主办权限判断，避免逐张发票重复查询。 */
    private boolean canAdjustAllocations(CaseRecord row, RequestContext context) {
        if (!APPLY_STATUSES.contains(row.getCaseStatus())) return false;
        boolean canEdit = users.getUserPermissionsInCurrentTenant(context.getUserId()).stream()
                .anyMatch(permission -> CaseRules.EDIT.equals(permission.getPerms()));
        if (!canEdit) return false;
        Integer leadCount = jdbc.queryForObject("""
                SELECT COUNT(*) FROM case_user_relation
                WHERE tenant_id=? AND case_id=? AND user_id=? AND relation_type='lead_lawyer' AND delete_flag=0
                """, Integer.class, context.getTenantId(), row.getId(), context.getUserId());
        return leadCount != null && leadCount > 0;
    }

    /** 仅分配异议导致的退回向本案主办开放调整提交。 */
    private boolean canResubmitAllocation(CaseInvoice invoice, List<CaseInvoiceAllocationVO> allocations,
            boolean canAdjustAllocations) {
        return canAdjustAllocations && CaseApplicationRules.REJECTED.equals(invoice.getInvoiceStatus())
                && allocations.stream().anyMatch(allocation -> "rejected".equals(allocation.getConsentStatus()));
    }

    /** 财务审核补录可选信息，未提交字段沿用申请快照。 */
    private void supplementReviewInfo(CaseInvoice invoice, CaseInvoiceRequest.Review request, RequestContext context) {
        if (request.paid() != null) invoice.setPaid(request.paid());
        if (Boolean.TRUE.equals(invoice.getPaid())) {
            if (request.payer() != null) invoice.setPayer(trim(request.payer()));
            if (request.paidAt() != null) invoice.setPaidAt(request.paidAt());
        } else {
            invoice.setPayer(null);
            invoice.setPaidAt(null);
        }
        if (request.email() != null) invoice.setEmail(trim(request.email()));
        if (request.contractId() != null) {
            String contractId = trim(request.contractId());
            if (contractId != null && contracts.selectCount(new LambdaQueryWrapper<CaseContract>()
                    .eq(CaseContract::getId, contractId).eq(CaseContract::getTenantId, context.getTenantId())
                    .eq(CaseContract::getCaseId, invoice.getCaseId()).eq(CaseContract::getContractType, "formal")
                    .in(CaseContract::getContractStatus, "approved", "effective", "terminated")
                    .eq(CaseContract::getDeleteFlag, 0)) == 0) {
                throw new IllegalArgumentException("关联合同不属于本案或已失效");
            }
            invoice.setContractId(contractId);
        }
        if (request.collectionMethod() != null) invoice.setCollectionMethod(trim(request.collectionMethod()));
        if (request.pickupLocation() != null) invoice.setPickupLocation(trim(request.pickupLocation()));
        if (request.recipientName() != null) invoice.setRecipientName(trim(request.recipientName()));
        if (request.recipientPhone() != null) invoice.setRecipientPhone(trim(request.recipientPhone()));
        if (request.province() != null) invoice.setProvince(trim(request.province()));
        if (request.city() != null) invoice.setCity(trim(request.city()));
        if (request.district() != null) invoice.setDistrict(trim(request.district()));
        if (request.detailAddress() != null) invoice.setDetailAddress(trim(request.detailAddress()));
        if (request.postalCode() != null) invoice.setPostalCode(trim(request.postalCode()));
        List<String> selected = request.receiptIds() == null ? receipts.selected(invoice)
                : request.receiptIds().stream().filter(StringUtils::hasText).toList();
        receipts.select(invoice, Boolean.TRUE.equals(invoice.getPaid()) ? selected : List.of(), context);
    }

    private boolean hasReviewSupplement(CaseInvoiceRequest.Review request) {
        return request.paid() != null || request.payer() != null || request.paidAt() != null || request.email() != null
                || request.contractId() != null || request.collectionMethod() != null || request.pickupLocation() != null
                || request.recipientName() != null || request.recipientPhone() != null || request.province() != null
                || request.city() != null || request.district() != null || request.detailAddress() != null
                || request.postalCode() != null || request.receiptIds() != null;
    }

    /** 使用显式SET保存可空字段，确保清空选择不会被MyBatis非空更新策略忽略。 */
    private void setReviewInfo(LambdaUpdateWrapper<CaseInvoice> update, CaseInvoice invoice) {
        update.set(CaseInvoice::getPaid, invoice.getPaid()).set(CaseInvoice::getPayer, invoice.getPayer())
                .set(CaseInvoice::getPaidAt, invoice.getPaidAt()).set(CaseInvoice::getEmail, invoice.getEmail())
                .set(CaseInvoice::getContractId, invoice.getContractId())
                .set(CaseInvoice::getCollectionMethod, invoice.getCollectionMethod())
                .set(CaseInvoice::getPickupLocation, invoice.getPickupLocation())
                .set(CaseInvoice::getRecipientName, invoice.getRecipientName())
                .set(CaseInvoice::getRecipientPhone, invoice.getRecipientPhone())
                .set(CaseInvoice::getProvince, invoice.getProvince()).set(CaseInvoice::getCity, invoice.getCity())
                .set(CaseInvoice::getDistrict, invoice.getDistrict())
                .set(CaseInvoice::getDetailAddress, invoice.getDetailAddress())
                .set(CaseInvoice::getPostalCode, invoice.getPostalCode())
                .set(CaseInvoice::getReceiptIds, invoice.getReceiptIds())
                .set(CaseInvoice::getRetentionRatio, invoice.getRetentionRatio());
    }

    /** 审核通过时按当前租户比例计提，后续配置修改不重算已通过发票。 */
    private void snapshotReserve(CaseInvoice invoice, RequestContext context) {
        List<CaseInvoiceAllocation> allocations = allocationMapper.selectList(new LambdaQueryWrapper<CaseInvoiceAllocation>()
                .eq(CaseInvoiceAllocation::getTenantId, context.getTenantId())
                .eq(CaseInvoiceAllocation::getCaseId, invoice.getCaseId())
                .eq(CaseInvoiceAllocation::getInvoiceId, invoice.getId())
                .eq(CaseInvoiceAllocation::getDeleteFlag, 0));
        for (CaseInvoiceAllocation allocation : allocations) {
            BigDecimal total = allocation.getPayableTotal() == null ? BigDecimal.ZERO : allocation.getPayableTotal();
            allocation.setReservePayable(total.multiply(invoice.getRetentionRatio()).setScale(2, RoundingMode.HALF_UP));
            EntityFillUtils.fillAuditFields(allocation, context, false);
            allocationMapper.updateById(allocation);
        }
    }

    /** 无发票文件权限的案件成员查看票面及本人分配时，无需加载案件附件。 */
    private Map<String, FileUploadVO> visibleInvoiceFiles(CaseRecord row, RequestContext context) {
        return canViewInvoiceFile(row, context) ? invoiceFileMap(row.getId()) : Map.of();
    }

    private void setInvoiceFileDetails(CaseInvoiceVO result, CaseInvoice invoice,
            Map<String, FileUploadVO> invoiceFiles) {
        FileUploadVO file = StringUtils.hasText(invoice.getFileRelationId())
                ? invoiceFiles.get(invoice.getFileRelationId()) : null;
        result.setFileRelationId(file == null ? null : invoice.getFileRelationId());
        result.setInvoiceFileName(file == null ? null : file.getFileName());
        result.setInvoiceFileNo(file == null ? null : file.getFileNo());
        result.setCanDownload(file != null && (CaseApplicationRules.APPROVED.equals(invoice.getInvoiceStatus())
                || CaseApplicationRules.INVOICE_ISSUED.equals(invoice.getInvoiceStatus())));
    }

    /** 申请入口同时验证权限和可申请状态，避免前端按钮状态成为权限边界。 */
    private void requireCanApply(CaseRecord row, RequestContext context) {
        if (!APPLY_STATUSES.contains(row.getCaseStatus())) throw new IllegalArgumentException("案件当前不能申请发票");
        boolean canEdit = users.getUserPermissionsInCurrentTenant(context.getUserId()).stream()
                .anyMatch(permission -> CaseRules.EDIT.equals(permission.getPerms()));
        if (!canEdit) throw new IllegalArgumentException("缺少案件编辑权限");
        access.requireHandler(row, context);
    }

    /** 申请可省略缴款与取件信息，明确使用快递时保留收件地址校验。 */
    private void validate(CaseInvoiceRequest.Apply request, CaseRecord row) {
        if (!APPLY_STATUSES.contains(row.getCaseStatus())) throw new IllegalArgumentException("案件当前不能申请发票");
        if ("courier".equals(request.collectionMethod())) validateCourierAddress(request.recipientName(), request.recipientPhone(),
                request.province(), request.city(), request.district(), request.detailAddress());
    }

    /** 已选择快递方式时必须有完整收件地址，未选择取件方式则不约束补充信息。 */
    private void validateCollectionInfo(CaseInvoice invoice) {
        if ("courier".equals(invoice.getCollectionMethod())) validateCourierAddress(invoice.getRecipientName(),
                invoice.getRecipientPhone(), invoice.getProvince(), invoice.getCity(), invoice.getDistrict(), invoice.getDetailAddress());
    }

    private void validateCourierAddress(String recipientName, String recipientPhone, String province, String city,
                                        String district, String detailAddress) {
        if (!StringUtils.hasText(recipientName) || !StringUtils.hasText(recipientPhone)
                || !StringUtils.hasText(province) || !StringUtils.hasText(city)
                || !StringUtils.hasText(district) || !StringUtils.hasText(detailAddress)) {
            throw new IllegalArgumentException("请完善快递收件地址");
        }
    }

    /** 分配主体只能来自当前案件有效的办理人员，不能信任客户端提交的姓名或角色。 */
    private List<CaseInvoiceAllocation> buildAllocations(String caseId, String allocationMode,
            List<CaseInvoiceRequest.Allocation> inputs, RequestContext context, BigDecimal invoiceAmount) {
        if (inputs == null || inputs.isEmpty()) {
            throw new IllegalArgumentException("请至少添加一名分配人员");
        }
        if (!"ratio".equals(allocationMode) && !"amount".equals(allocationMode)) {
            throw new IllegalArgumentException("无效的分配方式");
        }
        List<MemberSnapshot> members = jdbc.query("""
                SELECT r.user_id,r.relation_type,
                       COALESCE(NULLIF(r.user_name_snapshot,''),u.realname,u.username) AS member_name
                FROM case_user_relation r
                JOIN sys_user u ON u.id=r.user_id AND u.delete_flag=0 AND u.status=1
                JOIN sys_user_tenant t ON t.user_id=u.id AND t.tenant_id=r.tenant_id
                  AND t.delete_flag=0 AND t.status='1'
                WHERE r.tenant_id=? AND r.case_id=? AND r.delete_flag=0
                  AND r.relation_type IN ('lead_lawyer','co_lawyer','legal_assistant')
                FOR SHARE
                """, (rs, index) -> new MemberSnapshot(
                rs.getString("user_id"), rs.getString("relation_type"), rs.getString("member_name")),
                context.getTenantId(), caseId);
        if (members.stream().noneMatch(member -> CaseRules.LEAD.equals(member.relationType())
                && context.getUserId().equals(member.id()))) {
            throw new IllegalArgumentException("仅本案当前有效主办律师可提交发票分配");
        }
        Map<String, MemberSnapshot> membersById = new HashMap<>();
        for (MemberSnapshot member : members) membersById.put(member.id(), member);

        Set<String> selectedIds = new HashSet<>();
        for (CaseInvoiceRequest.Allocation allocation : inputs) {
            if (allocation == null || !StringUtils.hasText(allocation.subjectId())
                    || !selectedIds.add(allocation.subjectId())) {
                throw new IllegalArgumentException("分配人员不能为空且不能重复");
            }
            if (!membersById.containsKey(allocation.subjectId())) {
                throw new IllegalArgumentException("分配人员必须是本案有效的主办律师、协办律师或律师助理");
            }
        }

        invoiceAmount = invoiceAmount.setScale(2, RoundingMode.UNNECESSARY);
        List<BigDecimal> ratios = new ArrayList<>(inputs.size());
        List<BigDecimal> amounts = new ArrayList<>(inputs.size());
        if ("ratio".equals(allocationMode)) {
            BigDecimal ratioTotal = BigDecimal.ZERO;
            for (CaseInvoiceRequest.Allocation allocation : inputs) {
                if (allocation.ratio() == null || allocation.amount() != null) {
                    throw new IllegalArgumentException("比例分配请填写比例，不能同时填写分配金额");
                }
                BigDecimal ratio = allocation.ratio().setScale(4, RoundingMode.UNNECESSARY);
                if (ratio.signum() <= 0) {
                    throw new IllegalArgumentException("每位分配人员的分配比例必须大于0");
                }
                ratios.add(ratio);
                ratioTotal = ratioTotal.add(ratio);
            }
            if (ratioTotal.compareTo(ONE_HUNDRED) != 0) {
                throw new IllegalArgumentException("分配比例合计必须为100%");
            }
            int balancingIndex = largestIndex(ratios);
            BigDecimal amountTotal = BigDecimal.ZERO;
            for (int index = 0; index < ratios.size(); index++) {
                if (index == balancingIndex) {
                    amounts.add(null);
                    continue;
                }
                BigDecimal amount = invoiceAmount.multiply(ratios.get(index))
                        .divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP);
                amounts.add(amount);
                amountTotal = amountTotal.add(amount);
            }
            amounts.set(balancingIndex, invoiceAmount.subtract(amountTotal).setScale(2, RoundingMode.UNNECESSARY));
            if (amounts.stream().anyMatch(amount -> amount == null || amount.signum() <= 0)) {
                throw new IllegalArgumentException("每位分配人员的分配金额至少为0.01元");
            }
        } else {
            BigDecimal amountTotal = BigDecimal.ZERO;
            for (CaseInvoiceRequest.Allocation allocation : inputs) {
                if (allocation.amount() == null || allocation.ratio() != null) {
                    throw new IllegalArgumentException("金额分配请填写分配金额，不能同时填写分配比例");
                }
                BigDecimal amount = allocation.amount().setScale(2, RoundingMode.UNNECESSARY);
                if (amount.signum() <= 0) {
                    throw new IllegalArgumentException("每位分配人员的分配金额必须大于0");
                }
                amounts.add(amount);
                amountTotal = amountTotal.add(amount);
            }
            if (amountTotal.compareTo(invoiceAmount) != 0) {
                throw new IllegalArgumentException("分配金额合计必须等于发票金额");
            }
            int balancingIndex = largestIndex(amounts);
            BigDecimal ratioTotal = BigDecimal.ZERO;
            for (int index = 0; index < amounts.size(); index++) {
                if (index == balancingIndex) {
                    ratios.add(null);
                    continue;
                }
                BigDecimal ratio = amounts.get(index).multiply(ONE_HUNDRED)
                        .divide(invoiceAmount, 4, RoundingMode.DOWN);
                ratios.add(ratio);
                ratioTotal = ratioTotal.add(ratio);
            }
            ratios.set(balancingIndex, ONE_HUNDRED.subtract(ratioTotal).setScale(4, RoundingMode.UNNECESSARY));
        }

        List<CaseInvoiceAllocation> result = new ArrayList<>(inputs.size());
        for (int index = 0; index < inputs.size(); index++) {
            CaseInvoiceRequest.Allocation input = inputs.get(index);
            MemberSnapshot member = membersById.get(input.subjectId());
            BigDecimal amount = amounts.get(index);
            var allocation = new CaseInvoiceAllocation();
            allocation.setSubjectType(member.relationType());
            allocation.setSubjectId(member.id());
            allocation.setSubjectName(member.name());
            allocation.setAllocationRatio(ratios.get(index));
            allocation.setAllocationAmount(amount);
            allocation.setPayableTotal(amount);
            allocation.setReservePayable(new BigDecimal("0.00"));
            allocation.setReservePaid(new BigDecimal("0.00"));
            allocation.setConsentStatus(CaseRules.LEAD.equals(member.relationType()) ? "agreed" : "pending");
            if (CaseRules.LEAD.equals(member.relationType())) allocation.setConsentAt(LocalDateTime.now());
            result.add(allocation);
        }
        return result;
    }

    private int largestIndex(List<BigDecimal> values) {
        int largest = 0;
        for (int index = 1; index < values.size(); index++) {
            if (values.get(index).compareTo(values.get(largest)) > 0) largest = index;
        }
        return largest;
    }

    private Map<String, List<CaseInvoiceAllocationVO>> allocationVOs(
            List<String> invoiceIds, String caseId, RequestContext context) {
        if (invoiceIds.isEmpty()) return Map.of();
        var query = new LambdaQueryWrapper<CaseInvoiceAllocation>()
                .eq(CaseInvoiceAllocation::getTenantId, context.getTenantId())
                .eq(CaseInvoiceAllocation::getCaseId, caseId)
                .in(CaseInvoiceAllocation::getInvoiceId, invoiceIds)
                .eq(CaseInvoiceAllocation::getDeleteFlag, 0)
                .orderByAsc(CaseInvoiceAllocation::getCreateTime)
                .orderByAsc(CaseInvoiceAllocation::getId);
        if (isLimitedAllocationViewer(caseId, context)) {
            query.eq(CaseInvoiceAllocation::getSubjectId, context.getUserId());
        }
        List<CaseInvoiceAllocation> invoiceAllocations = allocationMapper.selectList(query);
        if (invoiceAllocations.isEmpty()) return Map.of();
        List<String> allocatedInvoiceIds = invoiceAllocations.stream()
                .map(CaseInvoiceAllocation::getInvoiceId).distinct().toList();
        Map<String, CaseInvoice> invoicesById = new HashMap<>();
        invoices.selectList(new LambdaQueryWrapper<CaseInvoice>()
                        .eq(CaseInvoice::getTenantId, context.getTenantId())
                        .eq(CaseInvoice::getCaseId, caseId)
                        .in(CaseInvoice::getId, allocatedInvoiceIds)
                        .eq(CaseInvoice::getDeleteFlag, 0))
                .forEach(invoice -> invoicesById.put(invoice.getId(), invoice));
        Map<String, BigDecimal> voidAmounts = completedVoidAmounts(allocatedInvoiceIds, caseId, context);
        Map<String, List<CaseInvoiceAllocationVO.Payment>> payments = paymentHistory(allocatedInvoiceIds, caseId, context);
        Map<String, List<CaseInvoiceAllocationVO>> result = new HashMap<>();
        invoiceAllocations.forEach(allocation -> {
            CaseInvoice invoice = invoicesById.get(allocation.getInvoiceId());
            BigDecimal voided = voidAmounts.get(allocation.getInvoiceId());
            BigDecimal reservePayable = CaseInvoicePaymentBalance.afterVoids(invoice, allocation.getReservePayable(), voided);
            BigDecimal payable = CaseInvoicePaymentBalance.afterVoids(invoice, allocation.getPayableTotal(), voided);
            CaseInvoiceAllocationVO value = allocationVO(allocation, context, reservePayable);
            List<CaseInvoiceAllocationVO.Payment> history = payments.getOrDefault(allocation.getId(), List.of());
            BigDecimal reservePaid = allocation.getReservePaid() == null ? BigDecimal.ZERO : allocation.getReservePaid();
            BigDecimal recordedReserve = history.stream().filter(CaseInvoiceAllocationVO.Payment::reserveFlag)
                    .map(CaseInvoiceAllocationVO.Payment::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
            reservePaid = reservePaid.max(recordedReserve);
            BigDecimal regularPaid = history.stream().filter(payment -> !payment.reserveFlag())
                    .map(CaseInvoiceAllocationVO.Payment::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
            value.setReservePaid(reservePaid);
            value.setPaidTotal(reservePaid.add(regularPaid));
            value.setPayments(history);
            var balance = CaseInvoicePaymentBalance.of(payable, reservePayable, regularPaid, reservePaid);
            value.setRemainingRegular(balance.remainingRegular());
            value.setRemainingReserve(balance.remainingReserve());
            result.computeIfAbsent(allocation.getInvoiceId(), key -> new ArrayList<>()).add(value);
        });
        return result;
    }

    /** 按发票批量加载付款历史，保留旧预留款流水并限制租户和案件。 */
    private Map<String, List<CaseInvoiceAllocationVO.Payment>> paymentHistory(
            List<String> invoiceIds, String caseId, RequestContext context) {
        Map<String, List<CaseInvoiceAllocationVO.Payment>> result = new HashMap<>();
        var parameters = new MapSqlParameterSource().addValue("tenantId", context.getTenantId())
                .addValue("caseId", caseId).addValue("invoiceIds", invoiceIds);
        new NamedParameterJdbcTemplate(jdbc).query("""
                SELECT id,allocation_id,transaction_type,amount,occurred_at,remark,applicant_name
                FROM case_finance_transaction
                WHERE tenant_id=:tenantId AND case_id=:caseId AND invoice_id IN (:invoiceIds)
                  AND transaction_type IN ('reserve_payment','allocation_payment')
                  AND approval_status='approved' AND settlement_status='completed' AND delete_flag=0
                ORDER BY occurred_at DESC,id DESC
                """, parameters, rs -> {
            result.computeIfAbsent(rs.getString("allocation_id"), key -> new ArrayList<>()).add(
                    new CaseInvoiceAllocationVO.Payment(rs.getString("id"), rs.getBigDecimal("amount"),
                            "reserve_payment".equals(rs.getString("transaction_type")),
                            rs.getObject("occurred_at", LocalDateTime.class), rs.getString("remark"),
                            rs.getString("applicant_name")));
        });
        return result;
    }

    private Map<String, BigDecimal> completedVoidAmounts(List<String> invoiceIds, String caseId,
                                                         RequestContext context) {
        Map<String, BigDecimal> result = new HashMap<>();
        if (invoiceIds.isEmpty()) return result;
        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("tenantId", context.getTenantId())
                .addValue("caseId", caseId)
                .addValue("invoiceIds", invoiceIds);
        new NamedParameterJdbcTemplate(jdbc).query("""
                SELECT invoice_id,SUM(void_amount) AS void_amount
                FROM case_finance_transaction
                WHERE tenant_id=:tenantId AND case_id=:caseId AND invoice_id IN (:invoiceIds)
                  AND transaction_type IN ('invoice_void','invoice_refund')
                  AND approval_status='approved' AND settlement_status='completed' AND delete_flag=0
                GROUP BY invoice_id
                """, parameters, rs -> {
            result.put(rs.getString("invoice_id"), rs.getBigDecimal("void_amount"));
        });
        return result;
    }

    private CaseInvoiceAllocationVO allocationVO(CaseInvoiceAllocation allocation, RequestContext context,
                                                 BigDecimal reservePayable) {
        var result = new CaseInvoiceAllocationVO();
        result.setId(allocation.getId());
        result.setCaseId(allocation.getCaseId());
        result.setInvoiceId(allocation.getInvoiceId());
        result.setSubjectType(allocation.getSubjectType());
        result.setSubjectId(allocation.getSubjectId());
        result.setSubjectName(allocation.getSubjectName());
        result.setAllocationRatio(allocation.getAllocationRatio());
        result.setAllocationAmount(allocation.getAllocationAmount());
        result.setPayableTotal(allocation.getPayableTotal());
        result.setReservePayable(reservePayable);
        result.setReservePaid(allocation.getReservePaid());
        result.setConsentStatus(allocation.getConsentStatus());
        if (CaseRules.LEAD.equals(allocation.getSubjectType()) && "pending".equals(allocation.getConsentStatus())) {
            result.setConsentStatus("agreed");
        }
        result.setConsentAt(allocation.getConsentAt());
        result.setConsentComment(allocation.getConsentComment());
        result.setCanConfirm(context.getUserId().equals(allocation.getSubjectId())
                && !CaseRules.LEAD.equals(allocation.getSubjectType())
                && "pending".equals(allocation.getConsentStatus()));
        return result;
    }

    /** 发票卡片已收金额仅计入该票关联且审核、结算均完成的收款。 */
    private Map<String, BigDecimal> receivedAmounts(List<String> invoiceIds, String caseId, RequestContext context) {
        if (invoiceIds.isEmpty()) return Map.of();
        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("tenantId", context.getTenantId())
                .addValue("caseId", caseId)
                .addValue("invoiceIds", invoiceIds);
        Map<String, BigDecimal> result = new HashMap<>();
        new NamedParameterJdbcTemplate(jdbc).query("""
                SELECT invoice_id,SUM(CASE
                    WHEN transaction_type='receipt' THEN amount
                    WHEN transaction_type IN ('refund','invoice_refund') THEN -amount
                    ELSE 0 END) AS received_amount
                FROM case_finance_transaction
                WHERE tenant_id=:tenantId AND case_id=:caseId AND invoice_id IN (:invoiceIds)
                  AND transaction_type IN ('receipt','refund','invoice_refund')
                  AND ((approval_status='approved' AND settlement_status='completed')
                    OR (settlement_status IS NULL AND transaction_status='confirmed'))
                  AND delete_flag=0
                GROUP BY invoice_id
                """, parameters, rs -> {
            result.put(rs.getString("invoice_id"), rs.getBigDecimal("received_amount"));
        });
        return result;
    }

    /** 律助、协办律师和业务员仅能看本人分配，财务主管、租户管理员及主办律师保留完整分配视图。 */
    private boolean isLimitedAllocationViewer(String caseId, RequestContext context) {
        if (reviewers.isFinanceManager(context) || users.isCurrentTenantAdministrator(context.getUserId())) return false;
        Integer leadCount = jdbc.queryForObject("""
                SELECT COUNT(*) FROM case_user_relation
                WHERE tenant_id=? AND case_id=? AND user_id=? AND relation_type='lead_lawyer' AND delete_flag=0
                """, Integer.class, context.getTenantId(), caseId, context.getUserId());
        if (leadCount != null && leadCount > 0) return false;
        Integer limitedCount = jdbc.queryForObject("""
                SELECT COUNT(*) FROM case_user_relation
                WHERE tenant_id=? AND case_id=? AND user_id=?
                  AND relation_type IN ('co_lawyer','legal_assistant','business_manager')
                  AND delete_flag=0
                """, Integer.class, context.getTenantId(), caseId, context.getUserId());
        return limitedCount != null && limitedCount > 0;
    }

    /** 单笔查询同时限定租户及逻辑删除状态，ID本身不构成访问授权。 */
    private CaseInvoice requireInvoice(String id,RequestContext context,boolean lock) {
        var query=new LambdaQueryWrapper<CaseInvoice>().eq(CaseInvoice::getId,id)
                .eq(CaseInvoice::getTenantId,context.getTenantId()).eq(CaseInvoice::getDeleteFlag,0);
        if (lock) query.last("FOR UPDATE");
        CaseInvoice invoice=invoices.selectOne(query);
        if (invoice==null) throw new IllegalArgumentException("发票申请不存在或无权访问");
        return invoice;
    }

    /** 完整证件号仅申请人和财务审核主管可读，普通案件可见用户不获得额外证件信息。 */
    private CaseInvoiceVO detailVO(CaseInvoice invoice,CaseRecord row,RequestContext context) {
        var result=toVO(invoice);
        result.setCaseNo(row.getCaseNo()); result.setCaseTitle(row.getCaseTitle());
        boolean finance = reviewers.isFinanceManager(context);
        List<CaseInvoiceAllocationVO> visibleAllocations = allocationVOs(List.of(invoice.getId()), row.getId(), context)
                .getOrDefault(invoice.getId(), List.of());
        if (!CaseApplicationRules.PENDING.equals(invoice.getInvoiceStatus())) {
            visibleAllocations.forEach(allocation -> allocation.setCanConfirm(false));
        }
        result.setAllocations(visibleAllocations);
        result.setCanResubmitAllocation(canResubmitAllocation(invoice, visibleAllocations,
                CaseApplicationRules.REJECTED.equals(invoice.getInvoiceStatus()) && canAdjustAllocations(row, context)));
        result.setCanConfirmAllocation(CaseApplicationRules.PENDING.equals(invoice.getInvoiceStatus())
                && visibleAllocations.stream()
                .anyMatch(allocation -> Boolean.TRUE.equals(allocation.getCanConfirm())
                        && context.getUserId().equals(allocation.getSubjectId())));
        result.setReceivableAmount(invoice.getInvoiceAmount());
        result.setReceivedAmount(receivedAmounts(List.of(invoice.getId()), invoice.getCaseId(), context)
                .getOrDefault(invoice.getId(), BigDecimal.ZERO.setScale(2)));
        if (context.getUserId().equals(invoice.getApplicantUserId()) || finance) result.setIdentityNumber(invoice.getIdentityNumber());
        result.setCanReview(canReview(invoice, row, finance));
        result.setCanRegisterPayment(canEditIssueInfo(invoice, finance)
                && !CaseRules.CANCELED.equals(row.getCaseStatus())
                && !CaseRules.isReadOnlyCaseStatus(row.getCaseStatus()));
        result.setCanEditIssueInfo(canEditIssueInfo(invoice, finance)
                && !CaseRules.CANCELED.equals(row.getCaseStatus()));
        setInvoiceFileDetails(result, invoice, visibleInvoiceFiles(row, context));
        return result;
    }

    /** 仅财务审核视图需要查询全体分配人的确认状态。 */
    private boolean canReview(CaseInvoice invoice, CaseRecord row, boolean finance) {
        return finance && CaseApplicationRules.PENDING.equals(invoice.getInvoiceStatus())
                && !CaseRules.CANCELED.equals(row.getCaseStatus())
                && !CaseRules.isReadOnlyCaseStatus(row.getCaseStatus()) && allAllocationsAgreed(invoice, false);
    }

    /** 只向当前租户财务主管开放审核通过或已开票记录的开票信息维护能力。 */
    private boolean canEditIssueInfo(CaseInvoice invoice, boolean finance) {
        return finance
                && (CaseApplicationRules.APPROVED.equals(invoice.getInvoiceStatus())
                || CaseApplicationRules.INVOICE_ISSUED.equals(invoice.getInvoiceStatus()));
    }

    /** 将开票信息登记和更正写入案件业务审计记录。 */
    private void saveIssueInfoAction(CaseRecord row, CaseInvoice invoice, RequestContext context, LocalDateTime updatedAt) {
        var action = new CaseBusinessAction();
        action.setId(IdWorker.getIdStr());
        action.setTenantId(context.getTenantId());
        action.setCaseId(row.getId());
        action.setStageCode(CaseRules.STAGE_CLOSING);
        action.setActionCode(CaseRules.ACTION_INVOICE_ISSUE_INFO_UPDATE);
        action.setActionStatus(invoice.getInvoiceStatus());
        action.setRelatedType("invoice");
        action.setRelatedId(invoice.getId());
        action.setOperatorUserId(context.getUserId());
        action.setOperatorName(reviewers.operatorName(context));
        action.setOperatedAt(updatedAt);
        action.setRemark("财务主管登记或更新开票信息");
        EntityFillUtils.fillAuditFields(action, context, true);
        actions.insert(action);
    }

    /** 审核通过时已同步登记开票信息，因此通过审核与开票记为同一业务事实。 */
    private void saveReviewAction(CaseRecord row,CaseInvoice invoice,boolean rejected,RequestContext context) {
        var action=new CaseBusinessAction();
        action.setId(IdWorker.getIdStr()); action.setTenantId(context.getTenantId()); action.setCaseId(row.getId());
        action.setStageCode(CaseRules.STAGE_CLOSING);
        action.setActionCode(rejected ? CaseApplicationRules.INVOICE_REJECT : CaseApplicationRules.INVOICE_APPROVE);
        action.setActionStatus(invoice.getInvoiceStatus()); action.setRelatedType("invoice"); action.setRelatedId(invoice.getId());
        action.setOperatorUserId(context.getUserId()); action.setOperatorName(invoice.getReviewerName());
        action.setOperatedAt(invoice.getReviewedAt()); action.setRemark(invoice.getReviewComment());
        EntityFillUtils.fillAuditFields(action,context,true);
        actions.insert(action);
    }

    /** 发票号码在当前租户有效发票中唯一，数据库唯一索引仍负责并发兜底。 */
    private void requireUniqueInvoiceNumber(CaseInvoice invoice, RequestContext context, String invoiceNumber) {
        Long duplicateCount = invoices.selectCount(new LambdaQueryWrapper<CaseInvoice>()
                .eq(CaseInvoice::getTenantId, context.getTenantId())
                .eq(CaseInvoice::getInvoiceNumber, invoiceNumber)
                .ne(CaseInvoice::getId, invoice.getId())
                .eq(CaseInvoice::getDeleteFlag, 0));
        if (duplicateCount != null && duplicateCount > 0) {
            throw new IllegalArgumentException("该发票号码已被使用");
        }
    }

    /** 发票号码允许业务侧输入空格，但保存前会去除首尾空格并限制数据库字段长度。 */
    private String normalizeInvoiceNumber(String invoiceNumber) {
        String normalized = trim(invoiceNumber);
        if (normalized == null) throw new IllegalArgumentException("请填写发票号码");
        if (normalized.length() > 100) throw new IllegalArgumentException("发票号码最多100个字符");
        return normalized;
    }

    /** 票据类型沿用个人与单位两个稳定编码，避免前后端自行解释自由文本。 */
    private String normalizeTicketType(String ticketType) {
        String normalized = trim(ticketType);
        if (!"personal".equals(normalized) && !"company".equals(normalized)) {
            throw new IllegalArgumentException("请选择有效的票据类型");
        }
        return normalized;
    }

    /** 案件已加锁仍保留版本谓词，使旧客户端下一次提交明确失败。 */
    private void updateCaseRevision(CaseRecord row,RequestContext context) {
        long previous=row.getRevision();
        LocalDateTime updatedAt=LocalDateTime.now();
        int updated=records.update(null,new LambdaUpdateWrapper<CaseRecord>()
                .eq(CaseRecord::getId,row.getId()).eq(CaseRecord::getTenantId,context.getTenantId())
                .eq(CaseRecord::getRevision,previous).eq(CaseRecord::getDeleteFlag,0)
                .set(CaseRecord::getRevision,previous+1).set(CaseRecord::getUpdateBy,context.getUsername())
                .set(CaseRecord::getUpdateTime,updatedAt));
        if (updated!=1) throw new IllegalArgumentException("案件已更新，请刷新后重试");
        row.setRevision(previous+1);
    }

    private CaseInvoiceVO toVO(CaseInvoice invoice) {
        var result = new CaseInvoiceVO();
        result.setId(invoice.getId()); result.setCaseId(invoice.getCaseId());
        result.setInvoiceTitle(invoice.getInvoiceTitle()); result.setInvoiceNumber(invoice.getInvoiceNumber());
        result.setInvoiceType(invoice.getInvoiceType()); result.setTicketType(invoice.getTicketType());
        result.setCollectionMethod(invoice.getCollectionMethod()); result.setServiceItem(invoice.getServiceItem());
        result.setPartyId(invoice.getPartyId());
        result.setGeneralTaxpayer(invoice.getGeneralTaxpayer()); result.setContactAddress(invoice.getContactAddress());
        result.setContactPhone(invoice.getContactPhone()); result.setQuantity(invoice.getQuantity());
        result.setUnit(invoice.getUnit()); result.setSpecification(invoice.getSpecification());
        result.setPaid(invoice.getPaid()); result.setPayer(invoice.getPayer()); result.setPaidAt(invoice.getPaidAt());
        result.setEmail(invoice.getEmail()); result.setContractId(invoice.getContractId());
        result.setPickupLocation(invoice.getPickupLocation()); result.setRecipientName(invoice.getRecipientName());
        result.setRecipientPhone(invoice.getRecipientPhone()); result.setProvince(invoice.getProvince());
        result.setCity(invoice.getCity()); result.setDistrict(invoice.getDistrict());
        result.setDetailAddress(invoice.getDetailAddress()); result.setPostalCode(invoice.getPostalCode());
        result.setFinanceRemark(invoice.getFinanceRemark()); result.setInvoiceStatus(invoice.getInvoiceStatus());
        result.setReceiptIds(receipts.selected(invoice)); result.setRetentionRatio(invoice.getRetentionRatio());
        result.setRevision(invoice.getRevision()); result.setReviewerUserId(invoice.getReviewerUserId());
        result.setReviewerName(invoice.getReviewerName()); result.setReviewedAt(invoice.getReviewedAt());
        result.setReviewComment(invoice.getReviewComment()); result.setCanReview(false);
        result.setInvoiceAmount(invoice.getInvoiceAmount()); result.setReceivableAmount(invoice.getInvoiceAmount());
        result.setAllocationMode(invoice.getAllocationMode());
        result.setAppliedAt(invoice.getAppliedAt());
        result.setIssuedAt(invoice.getIssuedAt()); result.setVoidedAt(invoice.getVoidedAt());
        result.setApplicantUserId(invoice.getApplicantUserId()); result.setApplicantName(invoice.getApplicantName());
        result.setRemark(invoice.getRemark());
        result.setCreateBy(invoice.getCreateBy()); result.setCreateTime(invoice.getCreateTime());
        result.setUpdateBy(invoice.getUpdateBy()); result.setUpdateTime(invoice.getUpdateTime());
        return result;
    }

    private String trim(String value) {
        if (value == null) return null;
        String result = value.trim();
        return result.isEmpty() ? null : result;
    }

    private record PartyIdentity(String name, String type, String idNo, String creditCode) {}
    private record MemberSnapshot(String id, String relationType, String name) {}
}

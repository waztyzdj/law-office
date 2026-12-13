package com.lawoffice.casefile.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.lawoffice.casefile.entity.CaseInvoiceAddress;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.mapper.CaseInvoiceAddressMapper;
import com.lawoffice.casefile.req.CaseInvoiceAddressRequest;
import com.lawoffice.casefile.service.ICaseAccessService;
import com.lawoffice.casefile.service.ICaseReviewAccessService;
import com.lawoffice.casefile.service.ICaseUserAddressService;
import com.lawoffice.casefile.vo.CaseInvoiceAddressVO;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.system.service.IUserService;
import com.lawoffice.util.EntityFillUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 维护租户用户级快递地址，不绑定发票或合同的申请历史。 */
@Service
@RequiredArgsConstructor
public class CaseUserAddressServiceImpl implements ICaseUserAddressService {
    private final CaseInvoiceAddressMapper addresses;
    private final ICaseAccessService access;
    private final ICaseReviewAccessService reviewers;
    private final IUserService users;

    @Override
    @Transactional(readOnly = true)
    public List<CaseInvoiceAddressVO> listForCurrentUser(RequestContext context) {
        return addresses.selectList(new LambdaQueryWrapper<CaseInvoiceAddress>()
                        .eq(CaseInvoiceAddress::getTenantId, context.getTenantId())
                        .eq(CaseInvoiceAddress::getUserId, context.getUserId())
                        .eq(CaseInvoiceAddress::getDeleteFlag, 0)
                        .orderByDesc(CaseInvoiceAddress::getDefaultFlag)
                        .orderByDesc(CaseInvoiceAddress::getUpdateTime))
                .stream().map(this::toVO).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CaseInvoiceAddressVO saveForCurrentUser(CaseInvoiceAddressRequest request, RequestContext context) {
        CaseRecord row = access.require(request.caseId(), context, false, null);
        requireWritableCase(row);
        requireAddressEditAccess(row, context);
        return saveAddress(request, context);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CaseInvoiceAddressVO saveForInvoiceReview(CaseInvoiceAddressRequest request, RequestContext context) {
        if (!reviewers.isFinanceManager(context)) {
            throw new IllegalArgumentException("仅当前租户财务主管可通过发票审核维护收件地址");
        }
        CaseRecord row = access.require(request.caseId(), context, true, null);
        requireWritableCase(row);
        return saveAddress(request, context);
    }

    /** 两类已授权业务入口统一保存到登录用户在当前租户下的地址簿。 */
    private CaseInvoiceAddressVO saveAddress(CaseInvoiceAddressRequest request, RequestContext context) {
        if (Boolean.TRUE.equals(request.defaultFlag())) clearDefaultAddresses(context);

        CaseInvoiceAddress address = findOwnedAddress(request.id(), context);
        boolean creating = address == null;
        if (creating) {
            if (request.id() != null && !request.id().isBlank()) {
                throw new IllegalArgumentException("收件地址不存在或不属于当前用户");
            }
            address = new CaseInvoiceAddress();
            address.setId(IdWorker.getIdStr());
            address.setTenantId(context.getTenantId());
            address.setUserId(context.getUserId());
        }
        address.setRecipientName(request.recipientName().trim());
        address.setRecipientPhone(request.recipientPhone().trim());
        address.setProvince(request.province().trim());
        address.setCity(request.city().trim());
        address.setDistrict(request.district().trim());
        address.setDetailAddress(request.detailAddress().trim());
        address.setPostalCode(request.postalCode() == null ? null : request.postalCode().trim());
        address.setDefaultFlag(Boolean.TRUE.equals(request.defaultFlag()));
        EntityFillUtils.fillAuditFields(address, context, creating);
        if (creating) addresses.insert(address); else addresses.updateById(address);
        return toVO(address);
    }

    /** 案件只读后禁止从任何业务入口改动收件地址。 */
    private void requireWritableCase(CaseRecord row) {
        if (CaseRules.isReadOnlyCaseStatus(row.getCaseStatus()))
            throw new IllegalArgumentException("案件结案后进入归档只读阶段，不能通过案件维护收件地址");
    }

    /** 只有有案件编辑权限的本案办理人或当前租户管理员可以改变地址簿。 */
    private void requireAddressEditAccess(CaseRecord row, RequestContext context) {
        boolean canEdit = users.getUserPermissionsInCurrentTenant(context.getUserId()).stream()
                .anyMatch(permission -> CaseRules.EDIT.equals(permission.getPerms()));
        if (!canEdit) throw new IllegalArgumentException("缺少案件编辑权限");
        try {
            access.requireHandler(row, context);
        } catch (IllegalArgumentException denied) {
            access.requireAdministrator(context);
        }
    }

    /** 默认标记必须在同一租户和用户范围内互斥。 */
    private void clearDefaultAddresses(RequestContext context) {
        List<CaseInvoiceAddress> existing = addresses.selectList(new LambdaQueryWrapper<CaseInvoiceAddress>()
                .eq(CaseInvoiceAddress::getTenantId, context.getTenantId())
                .eq(CaseInvoiceAddress::getUserId, context.getUserId())
                .eq(CaseInvoiceAddress::getDeleteFlag, 0));
        for (CaseInvoiceAddress address : existing) {
            if (Boolean.TRUE.equals(address.getDefaultFlag())) {
                address.setDefaultFlag(false);
                EntityFillUtils.fillAuditFields(address, context, false);
                addresses.updateById(address);
            }
        }
    }

    /** 地址更新只能命中当前租户及当前用户的数据。 */
    private CaseInvoiceAddress findOwnedAddress(String id, RequestContext context) {
        if (id == null || id.isBlank()) return null;
        return addresses.selectOne(new LambdaQueryWrapper<CaseInvoiceAddress>()
                .eq(CaseInvoiceAddress::getId, id)
                .eq(CaseInvoiceAddress::getTenantId, context.getTenantId())
                .eq(CaseInvoiceAddress::getUserId, context.getUserId())
                .eq(CaseInvoiceAddress::getDeleteFlag, 0));
    }

    private CaseInvoiceAddressVO toVO(CaseInvoiceAddress address) {
        var result = new CaseInvoiceAddressVO();
        result.setId(address.getId());
        result.setRecipientName(address.getRecipientName());
        result.setRecipientPhone(address.getRecipientPhone());
        result.setProvince(address.getProvince());
        result.setCity(address.getCity());
        result.setDistrict(address.getDistrict());
        result.setDetailAddress(address.getDetailAddress());
        result.setPostalCode(address.getPostalCode());
        result.setDefaultFlag(address.getDefaultFlag());
        return result;
    }
}

package com.lawoffice.casefile.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lawoffice.casefile.entity.CaseRecord;
import com.lawoffice.casefile.mapper.CaseTodoMapper;
import com.lawoffice.casefile.service.ICaseAccessService;
import com.lawoffice.casefile.service.ICaseReviewAccessService;
import com.lawoffice.casefile.service.ICaseTodoService;
import com.lawoffice.casefile.vo.CaseTodoVO;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.framework.vo.PageVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 阶段、申请审核、收款确认与本人发票分配确认共享待办，办理后保留各人的独立已办记录。 */
@Service
@RequiredArgsConstructor
public class CaseTodoServiceImpl implements ICaseTodoService {
    private static final Set<String> STAGE_CODES = Set.of(
            "intake", "contract", "closing", "receipt", "contract_application",
            "letter_application", "invoice_application", "invoice_allocation", "invoice_allocation_adjustment");
    private static final Set<String> TODO_STATUSES = Set.of("pending");
    private static final Set<String> DONE_STATUSES = Set.of("approved", "rejected", "agreed", "issued");
    private static final DateTimeFormatter DATE_TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ICaseAccessService access;
    private final ICaseReviewAccessService reviewAccess;
    private final CaseTodoMapper tasks;

    @Override
    @Transactional(readOnly = true)
    public PageVO<CaseTodoVO> page(int pageNum, int pageSize, boolean done, RequestContext context) {
        return page(pageNum, pageSize, done, Map.of(), context);
    }

    @Override
    @Transactional(readOnly = true)
    public PageVO<CaseTodoVO> page(int pageNum, int pageSize, boolean done,
                                   Map<String, Object> queryParams, RequestContext context) {
        int current = Math.max(1, pageNum);
        int size = Math.min(200, Math.max(1, pageSize));
        QueryWrapper<CaseRecord> visible = access.visible(context);
        boolean risk = done || reviewAccess.isRiskManager(context);
        boolean finance = done || reviewAccess.isFinanceManager(context);
        var page = tasks.pageTasks(new Page<>(current, size), visible, context.getTenantId(), context.getUserId(),
                done, buildTaskFilter(queryParams, done), risk, finance, true);
        return new PageVO<>(page.getRecords(), page.getTotal(), current, size);
    }

    @Override
    @Transactional(readOnly = true)
    public long count(boolean done, RequestContext context) {
        QueryWrapper<CaseRecord> visible = access.visible(context);
        boolean risk = done || reviewAccess.isRiskManager(context);
        boolean finance = done || reviewAccess.isFinanceManager(context);
        return tasks.countTasks(visible, context.getTenantId(), context.getUserId(), done, risk, finance, true);
    }

    private QueryWrapper<CaseTodoVO> buildTaskFilter(Map<String, Object> queryParams, boolean done) {
        QueryWrapper<CaseTodoVO> filter = new QueryWrapper<>();
        filter.setParamAlias("taskFilter");
        if (queryParams == null || queryParams.isEmpty()) return filter;
        if (queryParams.size() > 7) throw new IllegalArgumentException("案件待办筛选条件过多");

        queryParams.forEach((key, value) -> {
            int separator = key == null ? -1 : key.lastIndexOf('_');
            if (separator < 1 || separator == key.length() - 1) {
                throw new IllegalArgumentException("案件待办筛选条件无效");
            }
            String field = key.substring(0, separator);
            String operator = key.substring(separator + 1);
            if (value == null || value instanceof String text && text.isBlank()) return;

            switch (field) {
                case "caseNo" -> applyTextFilter(filter, "case_no", operator, value);
                case "caseTitle" -> applyTextFilter(filter, "case_title", operator, value);
                case "submitterName" -> applyTextFilter(filter, "submitter_name", operator, value);
                case "stageCode" -> applyEnumFilter(filter, "stage_code", operator, value, STAGE_CODES);
                case "status" -> applyEnumFilter(
                        filter, "status", operator, value, done ? DONE_STATUSES : TODO_STATUSES);
                case "submittedAt" -> applyDateTimeFilter(filter, "submitted_at", operator, value);
                case "reviewedAt" -> applyDateTimeFilter(filter, "reviewed_at", operator, value);
                default -> throw new IllegalArgumentException("不支持的案件待办筛选字段");
            }
        });
        return filter;
    }

    private void applyTextFilter(QueryWrapper<CaseTodoVO> filter, String column,
                                 String operator, Object rawValue) {
        if (operator.equals("in")) {
            List<String> values = parseValues(rawValue);
            if (!values.isEmpty()) filter.in(column, values);
            return;
        }
        String value = requireString(rawValue);
        switch (operator) {
            case "like" -> filter.apply(column + " LIKE {0} ESCAPE '!'", "%" + escapeLike(value) + "%");
            case "likestart" -> filter.apply(column + " LIKE {0} ESCAPE '!'", escapeLike(value) + "%");
            case "likeend" -> filter.apply(column + " LIKE {0} ESCAPE '!'", "%" + escapeLike(value));
            case "eq" -> filter.eq(column, value);
            case "ne" -> filter.ne(column, value);
            default -> throw new IllegalArgumentException("案件待办文本筛选条件无效");
        }
    }

    private void applyEnumFilter(QueryWrapper<CaseTodoVO> filter, String column,
                                 String operator, Object rawValue, Set<String> allowedValues) {
        if (!operator.equals("in") && !operator.equals("eq")) {
            throw new IllegalArgumentException("案件待办枚举筛选条件无效");
        }
        List<String> values = parseValues(rawValue);
        if (values.stream().anyMatch(value -> !allowedValues.contains(value))) {
            throw new IllegalArgumentException("案件待办筛选值无效");
        }
        if (values.isEmpty()) return;
        if (operator.equals("eq")) filter.eq(column, values.get(0));
        else filter.in(column, values);
    }

    private void applyDateTimeFilter(QueryWrapper<CaseTodoVO> filter, String column,
                                    String operator, Object rawValue) {
        if (operator.equals("between")) {
            List<String> values = parseValues(rawValue);
            if (values.size() != 2) throw new IllegalArgumentException("日期范围必须包含起止时间");
            LocalDateTime start = parseDateTime(values.get(0));
            LocalDateTime end = parseDateTime(values.get(1));
            if (start.isAfter(end)) throw new IllegalArgumentException("日期范围起始时间不能晚于结束时间");
            filter.between(column, start, end);
            return;
        }

        LocalDateTime value = parseDateTime(requireString(rawValue));
        switch (operator) {
            case "eq" -> filter.eq(column, value);
            case "gt" -> filter.gt(column, value);
            case "ge" -> filter.ge(column, value);
            case "lt" -> filter.lt(column, value);
            case "le" -> filter.le(column, value);
            default -> throw new IllegalArgumentException("案件待办日期筛选条件无效");
        }
    }

    private List<String> parseValues(Object rawValue) {
        if (rawValue instanceof Collection<?> collection) {
            return collection.stream().map(this::requireString).filter(value -> !value.isBlank()).toList();
        }
        return java.util.Arrays.stream(requireString(rawValue).split(","))
                .map(String::trim).filter(value -> !value.isBlank()).toList();
    }

    private String requireString(Object rawValue) {
        if (rawValue instanceof String value) return value.trim();
        if (rawValue instanceof Number || rawValue instanceof Enum<?>) return rawValue.toString();
        throw new IllegalArgumentException("案件待办筛选值格式无效");
    }

    private LocalDateTime parseDateTime(String value) {
        try {
            return LocalDateTime.parse(value, DATE_TIME_FORMAT);
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("案件待办日期格式无效");
        }
    }

    private String escapeLike(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}

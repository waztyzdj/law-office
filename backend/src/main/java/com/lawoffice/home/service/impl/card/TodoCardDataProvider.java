package com.lawoffice.home.service.impl.card;

import com.lawoffice.casefile.constant.CaseFinanceRules;
import com.lawoffice.casefile.constant.CaseApplicationRules;
import com.lawoffice.casefile.constant.CaseRules;
import com.lawoffice.casefile.service.ICaseTodoService;
import com.lawoffice.casefile.vo.CaseTodoVO;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.framework.result.BaseResult;
import com.lawoffice.framework.vo.PageVO;
import com.lawoffice.home.constant.HomeWorkbenchConstants;
import com.lawoffice.home.entity.WorkbenchCard;
import com.lawoffice.home.req.WorkbenchCardDataReq;
import com.lawoffice.home.service.IWorkbenchCardDataProvider;
import com.lawoffice.home.vo.WorkbenchCardDataVO;
import com.lawoffice.workflow.req.TaskPageReq;
import com.lawoffice.workflow.service.IRuntimeService;
import com.lawoffice.workflow.vo.RuntimeTaskVO;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
public class TodoCardDataProvider extends AbstractWorkbenchCardDataProvider implements IWorkbenchCardDataProvider {

    private final IRuntimeService runtimeService;
    private final ICaseTodoService caseTodos;

    public TodoCardDataProvider(IRuntimeService runtimeService, ICaseTodoService caseTodos) {
        this.runtimeService = runtimeService;
        this.caseTodos = caseTodos;
    }

    @Override
    public boolean supports(String cardCode) {
        return HomeWorkbenchConstants.CARD_TODO.equals(cardCode);
    }

    @Override
    public WorkbenchCardDataVO loadData(WorkbenchCardDataReq req, WorkbenchCard card, RequestContext context) {
        int fetchLimit = resolveListFetchLimit();
        long todoTotal = runtimeService.countTodoTasks(context);
        long doneTotal = runtimeService.countDoneTasks(context);
        PageVO<RuntimeTaskVO> todoPage = todoTotal > 0 ? loadTodoPage(fetchLimit, context) : null;
        PageVO<RuntimeTaskVO> donePage = doneTotal > 0 ? loadDonePage(fetchLimit, context) : null;
        PageVO<CaseTodoVO> caseTodoPage = caseTodos.page(1, fetchLimit, false, context);
        PageVO<CaseTodoVO> caseDonePage = caseTodos.page(1, fetchLimit, true, context);

        WorkbenchCardDataVO vo = emptyData(card);
        vo.getSummary().put("todoTotal", todoTotal + caseTodoPage.getTotal());
        vo.getSummary().put("doneTotal", doneTotal + caseDonePage.getTotal());
        long overdue = todoPage == null || todoPage.getRecords() == null ? 0 : todoPage.getRecords().stream()
                .filter(task -> task.getDueTime() != null && task.getDueTime().isBefore(LocalDateTime.now()))
                .count();
        vo.getSummary().put("urgent", overdue);
        List<Map<String, Object>> items = new ArrayList<>();
        items.addAll(mapTodoItems(todoPage));
        items.addAll(mapDoneItems(donePage));
        items.addAll(mapCaseItems(caseTodoPage, false));
        items.addAll(mapCaseItems(caseDonePage, true));
        items.sort(java.util.Comparator.comparing(
                value -> (LocalDateTime) value.get("occurTime"),
                java.util.Comparator.nullsLast(java.util.Comparator.reverseOrder())));
        vo.setItems(items);
        return vo;
    }

    /** 案件待办直达案件详情，由案件自己的状态及角色规则决定能否办理。 */
    private List<Map<String, Object>> mapCaseItems(PageVO<CaseTodoVO> page, boolean done) {
        return page.getRecords().stream().map(task -> {
            String title = switch (task.getStageCode()) {
                case CaseFinanceRules.TASK_STAGE -> switch (task.getRequestType() == null ? "" : task.getRequestType()) {
                    case CaseFinanceRules.RECEIPT -> "确认收款";
                    case CaseFinanceRules.REFUND -> "退费申请审核";
                    case CaseFinanceRules.INVOICE_VOID -> "退票申请审核";
                    case CaseFinanceRules.INVOICE_REFUND -> "退票退费申请审核";
                    default -> "财务申请审核";
                };
                case CaseApplicationRules.CONTRACT_TASK_STAGE -> "合同申请审核";
                case CaseApplicationRules.LETTER_TASK_STAGE -> "函件申请审核";
                case CaseApplicationRules.INVOICE_TASK_STAGE -> "发票申请审核";
                case CaseApplicationRules.INVOICE_ALLOCATION_TASK_STAGE -> "发票分配确认";
                case CaseApplicationRules.INVOICE_ALLOCATION_ADJUSTMENT_TASK_STAGE -> "发票分配调整";
                case CaseRules.STAGE_INTAKE -> "收案风控审核";
                case CaseRules.STAGE_CONTRACT -> "合同风控审核";
                case CaseRules.STAGE_CLOSING -> "结案风控审核";
                default -> "风控审核";
            };
            String path = "/case/management?caseId=" + task.getCaseId();
            if (CaseFinanceRules.TASK_STAGE.equals(task.getStageCode())) {
                path += "&tab=finance&requestType=" + task.getRequestType() + "&requestId=" + task.getId();
            } else if (task.getRequestType() != null && task.getRequestId() != null) {
                path += "&requestType=" + task.getRequestType() + "&requestId=" + task.getRequestId();
            }
            return item(task.getId(), title + "：" + task.getCaseTitle(),
                    done ? "done" : "todo", task.getStatus(), done ? task.getReviewedAt() : task.getSubmittedAt(),
                    HomeWorkbenchConstants.TARGET_TYPE_ROUTE, path, task.getCaseId());
        }).toList();
    }

    private PageVO<RuntimeTaskVO> loadTodoPage(int limit, RequestContext context) {
        TaskPageReq pageReq = new TaskPageReq();
        pageReq.setPageNum(1);
        pageReq.setPageSize(limit);
        pageReq.setSortField("createTime");
        pageReq.setSortOrder("desc");
        BaseResult<PageVO<RuntimeTaskVO>> result = runtimeService.pageTodo(pageReq, context);
        return requireSuccessPage(result);
    }

    private PageVO<RuntimeTaskVO> loadDonePage(int limit, RequestContext context) {
        TaskPageReq pageReq = new TaskPageReq();
        pageReq.setPageNum(1);
        pageReq.setPageSize(limit);
        pageReq.setSortField("completeTime");
        pageReq.setSortOrder("desc");
        BaseResult<PageVO<RuntimeTaskVO>> result = runtimeService.pageDone(pageReq, context);
        return requireSuccessPage(result);
    }

    private List<Map<String, Object>> mapTodoItems(PageVO<RuntimeTaskVO> page) {
        if (page == null || page.getRecords() == null) {
            return List.of();
        }
        return page.getRecords().stream()
                .map(task -> {
                    Map<String, Object> item = item(
                            task.getId(),
                            task.getInstanceTitle(),
                            "todo",
                            task.getDueTime() != null && task.getDueTime().isBefore(LocalDateTime.now()) ? "overdue" : task.getStatus(),
                            task.getStartTime(),
                            HomeWorkbenchConstants.TARGET_TYPE_ROUTE,
                            "/workflow/todo",
                            task.getId());
                    item.put("instanceId", task.getProcessInstanceId());
                    return item;
                })
                .toList();
    }

    private List<Map<String, Object>> mapDoneItems(PageVO<RuntimeTaskVO> page) {
        if (page == null || page.getRecords() == null) {
            return List.of();
        }
        return page.getRecords().stream()
                .map(task -> {
                    Map<String, Object> item = item(
                            task.getId(),
                            task.getInstanceTitle(),
                            "done",
                            task.getStatus(),
                            task.getCompleteTime(),
                            HomeWorkbenchConstants.TARGET_TYPE_ROUTE,
                            "/workflow/done",
                            task.getProcessInstanceId());
                    item.put("instanceId", task.getProcessInstanceId());
                    return item;
                })
                .toList();
    }
}

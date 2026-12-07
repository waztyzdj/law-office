package com.lawoffice.home.service.impl.card;

import com.lawoffice.casefile.service.ICasePageService;
import com.lawoffice.casefile.service.ICaseTodoService;
import com.lawoffice.framework.dto.RequestContext;
import com.lawoffice.home.constant.HomeWorkbenchConstants;
import com.lawoffice.home.entity.WorkbenchCard;
import com.lawoffice.home.req.WorkbenchCardDataReq;
import com.lawoffice.home.service.IWorkbenchCardDataProvider;
import com.lawoffice.home.vo.WorkbenchCardDataVO;
import com.lawoffice.message.constant.MessageConstants;
import com.lawoffice.message.service.IMessageService;
import com.lawoffice.workflow.service.IRuntimeService;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class MetricsCardDataProvider extends AbstractWorkbenchCardDataProvider implements IWorkbenchCardDataProvider {

    private final IRuntimeService runtimeService;
    private final IMessageService messageService;
    private final ICaseTodoService caseTodos;
    private final ICasePageService casePages;

    public MetricsCardDataProvider(IRuntimeService runtimeService, IMessageService messageService,
            ICaseTodoService caseTodos, ICasePageService casePages) {
        this.runtimeService = runtimeService;
        this.messageService = messageService;
        this.caseTodos = caseTodos;
        this.casePages = casePages;
    }

    @Override
    public boolean supports(String cardCode) {
        return HomeWorkbenchConstants.CARD_METRICS.equals(cardCode);
    }

    @Override
    public WorkbenchCardDataVO loadData(WorkbenchCardDataReq req, WorkbenchCard card, RequestContext context) {
        long todoTotal = todoTotal(context);
        long doneTotal = doneTotal(context);
        long caseTotal = casePages.countMine(context);
        long messageTotal = messageTotal(context);

        WorkbenchCardDataVO vo = emptyData(card);
        vo.getSummary().put("todoTotal", todoTotal);
        vo.getSummary().put("doneTotal", doneTotal);
        vo.getSummary().put("caseTotal", caseTotal);
        vo.getSummary().put("messageTotal", messageTotal);
        vo.setItems(List.of(
                metricItem("todoTotal", "我的待办", todoTotal, "/case-approval/todo", "blue", "lucide:check-square"),
                metricItem("doneTotal", "我的已办", doneTotal, "/case-approval/done", "indigo", "lucide:check-check"),
                metricItem("caseTotal", "我的案件", caseTotal,
                        "/case/management?scope=mine", "cyan", "lucide:briefcase-business"),
                metricItem("messageTotal", "我的消息", messageTotal, "/message-center?tab=inbox", "orange", "lucide:bell")
        ));
        return vo;
    }

    private long todoTotal(RequestContext context) {
        return runtimeService.countTodoTasks(context) + caseTodos.count(false, context);
    }

    private long doneTotal(RequestContext context) {
        return runtimeService.countDoneTasks(context) + caseTodos.count(true, context);
    }

    private long messageTotal(RequestContext context) {
        return messageService.countInbox(context.getUsername(), MessageConstants.READ_STATUS_UNREAD, null);
    }

    private Map<String, Object> metricItem(String code, String title, long value, String targetPath,
            String tone, String icon) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", code);
        item.put("title", title);
        item.put("type", "metric");
        item.put("value", value);
        item.put("tone", tone);
        item.put("icon", icon);
        item.put("targetType", HomeWorkbenchConstants.TARGET_TYPE_ROUTE);
        item.put("targetPath", targetPath);
        return item;
    }
}

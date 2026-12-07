import type { RouteRecordRaw } from 'vue-router';

const routes: RouteRecordRaw[] = [
  {
    path: '/case-approval',
    name: 'CaseApproval',
    meta: { title: '案件审批', icon: 'lucide:clipboard-check', order: 16 },
    children: [
      {
        path: '/case-approval/todo',
        name: 'CaseApprovalTodo',
        component: () => import('#/views/case/approval/index.vue'),
        meta: { title: '我的待办', icon: 'lucide:list-todo' },
      },
      {
        path: '/case-approval/done',
        name: 'CaseApprovalDone',
        component: () => import('#/views/case/approval/index.vue'),
        meta: { title: '我的已办', icon: 'lucide:check-check' },
      },
      {
        path: '/case-approval/cc',
        name: 'CaseApprovalCc',
        component: () => import('#/views/workflow/runtime/cc/index.vue'),
        meta: { title: '我的抄送', icon: 'lucide:send' },
      },
      {
        path: '/case-approval/favorite',
        name: 'CaseApprovalFavorite',
        component: () => import('#/views/case/approval/favorite/index.vue'),
        meta: { title: '我的收藏', icon: 'lucide:bookmark' },
      },
    ],
  },
];

export default routes;

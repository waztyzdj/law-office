import type { RouteRecordRaw } from 'vue-router';
const routes: RouteRecordRaw[] = [
  {
    path: '/case',
    name: 'Case',
    meta: { title: '案件管理', icon: 'lucide:briefcase', order: 14 },
    children: [
      {
        path: '/case/management',
        name: 'CaseManagement',
        component: () => import('#/views/case/management/index.vue'),
        meta: { title: '案件列表', icon: 'lucide:clipboard-list' },
      },
      {
        path: '/case/cause',
        name: 'CaseCause',
        component: () => import('#/views/case/cause/index.vue'),
        meta: { title: '案由管理', icon: 'lucide:scale' },
      },
      {
        path: '/case/project-type',
        name: 'CaseProjectType',
        component: () => import('#/views/case/project-type/index.vue'),
        meta: { title: '项目类型管理', icon: 'lucide:folder-tree' },
      },
    ],
  },
];
export default routes;

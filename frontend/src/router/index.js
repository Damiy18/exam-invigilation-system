import { createRouter, createWebHashHistory } from 'vue-router'
import AdminLayout from '../layout/AdminLayout.vue'
import ArrangementList from '../views/ArrangementList.vue'
import ArrangementDetail from '../views/ArrangementDetail.vue'
import TeachersView from '../views/TeachersView.vue'
import ClassroomsView from '../views/ClassroomsView.vue'
import RoundsView from '../views/RoundsView.vue'
import ExamsView from '../views/ExamsView.vue'
import LeavesView from '../views/LeavesView.vue'

const routes = [
  {
    path: '/',
    component: AdminLayout,
    redirect: '/arrangements',
    children: [
      {
        path: 'arrangements',
        name: 'arrangements',
        component: ArrangementList,
        meta: { title: '监考安排', group: '考试组织' }
      },
      {
        path: 'arrangements/:id',
        name: 'arrangement-detail',
        component: ArrangementDetail,
        meta: { title: '监考详情', group: '考试组织', activeMenu: '/arrangements' }
      },
      {
        path: 'exams',
        name: 'exams',
        component: ExamsView,
        meta: { title: '考试管理', group: '考试组织' }
      },
      {
        path: 'rounds',
        name: 'rounds',
        component: RoundsView,
        meta: { title: '考试批次', group: '考试组织' }
      },
      {
        path: 'teachers',
        name: 'teachers',
        component: TeachersView,
        meta: { title: '教师管理', group: '基础数据' }
      },
      {
        path: 'classrooms',
        name: 'classrooms',
        component: ClassroomsView,
        meta: { title: '教室管理', group: '基础数据' }
      },
      {
        path: 'leaves',
        name: 'leaves',
        component: LeavesView,
        meta: { title: '请假管理', group: '考试组织' }
      }
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/arrangements' }
]

const router = createRouter({
  history: createWebHashHistory(),
  routes,
  scrollBehavior() {
    return { top: 0 }
  }
})

router.afterEach((to) => {
  document.title = `${to.meta.title || '教务管理'} - 高校监考安排管理系统`
})

export default router

<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'

const route = useRoute()

const activeMenu = computed(() => route.meta.activeMenu || route.path)
const currentTitle = computed(() => route.meta.title || '教务管理')
const today = computed(() => new Intl.DateTimeFormat('zh-CN', {
  year: 'numeric',
  month: 'long',
  day: 'numeric',
  weekday: 'long',
  timeZone: 'Asia/Shanghai'
}).format(new Date()))
</script>

<template>
  <div class="admin-layout">
    <aside class="sidebar">
      <div class="brand-block">
        <div class="brand-badge">
          <el-icon :size="22"><Reading /></el-icon>
        </div>
        <div>
          <div class="brand-title">高校监考安排</div>
          <div class="brand-subtitle">管理系统</div>
        </div>
      </div>

      <div class="side-scroll">
        <div class="menu-caption">考试组织</div>
        <el-menu
          :default-active="activeMenu"
          router
          class="side-menu"
          background-color="transparent"
          text-color="#c5d3e5"
          active-text-color="#ffffff"
        >
          <el-menu-item index="/arrangements">
            <el-icon><Calendar /></el-icon>
            <span>监考安排</span>
          </el-menu-item>
          <el-menu-item index="/exams">
            <el-icon><Tickets /></el-icon>
            <span>考试管理</span>
          </el-menu-item>
          <el-menu-item index="/rounds">
            <el-icon><Collection /></el-icon>
            <span>考试批次</span>
          </el-menu-item>
          <el-menu-item index="/leaves">
            <el-icon><Timer /></el-icon>
            <span>请假管理</span>
          </el-menu-item>
        </el-menu>

        <div class="menu-caption">基础数据</div>
        <el-menu
          :default-active="activeMenu"
          router
          class="side-menu"
          background-color="transparent"
          text-color="#c5d3e5"
          active-text-color="#ffffff"
        >
          <el-menu-item index="/teachers">
            <el-icon><User /></el-icon>
            <span>教师管理</span>
          </el-menu-item>
          <el-menu-item index="/classrooms">
            <el-icon><House /></el-icon>
            <span>教室管理</span>
          </el-menu-item>
        </el-menu>
      </div>

      <div class="sidebar-footer">
        <div class="footer-line">教务管理 · 监考辅助</div>
        <div class="footer-version">Spring Boot 3 + Vue 3</div>
      </div>
    </aside>

    <div class="main-shell">
      <header class="topbar">
        <div class="topbar-left">
          <el-breadcrumb separator="/">
            <el-breadcrumb-item :to="{ path: '/arrangements' }">教务管理</el-breadcrumb-item>
            <el-breadcrumb-item>{{ currentTitle }}</el-breadcrumb-item>
          </el-breadcrumb>
        </div>
        <div class="topbar-right">
          <span class="term-badge">单管理员模式</span>
          <span class="topbar-date">{{ today }}</span>
        </div>
      </header>
      <main class="page-main">
        <router-view />
      </main>
    </div>
  </div>
</template>

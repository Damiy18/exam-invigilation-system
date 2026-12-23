<script setup>
import { computed } from 'vue'
import { statusTagType } from '../utils/status'

const props = defineProps({
  status: { type: String, default: 'DRAFT' },
  label: { type: String, default: '' }
})

const tagType = computed(() => statusTagType(props.status))
</script>

<template>
  <el-tag :type="tagType" effect="light" size="small" class="status-tag" disable-transitions>
    {{ label || status }}
  </el-tag>
</template>

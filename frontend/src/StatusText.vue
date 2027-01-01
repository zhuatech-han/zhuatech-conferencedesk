<script setup>
defineProps({ text: { type: String, required: true } });
</script>
<template>
  <span
    class="record-status"
    :class="{
      'record-status--success': ['启用', '成功', '已签到', '开放'].includes(
        text,
      ),
      'record-status--pending': ['候补', '待确认', '退款中', '未读'].includes(
        text,
      ),
      'record-status--error': ['超时', '失败', '拒绝', '已冻结'].includes(text),
      progress: ['已报名', '报名中'].includes(text),
    }"
    ><i class="record-status-dot" aria-hidden="true"></i>{{ text }}</span
  >
</template>

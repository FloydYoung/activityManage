<script setup>
import { computed } from 'vue'

const props = defineProps({
  form: { type: Object, required: true },
  orgType: String,
  maxDataScope: String,
  builtin: Boolean,
})
const scopes = computed(() => {
  const values = [{ value: 'SELF', label: '本人数据' }]
  if (['CURRENT_ORGANIZATION', 'ORGANIZATION_AND_DESCENDANTS'].includes(props.maxDataScope)) {
    values.push({ value: 'CURRENT_ORGANIZATION', label: '当前组织' })
  }
  if (props.maxDataScope === 'ORGANIZATION_AND_DESCENDANTS' && ['SCHOOL', 'COLLEGE'].includes(props.orgType)) {
    values.push({ value: 'ORGANIZATION_AND_DESCENDANTS', label: '当前组织及下级组织' })
  }
  return values
})
</script>

<template>
  <el-form label-width="88px">
    <el-form-item v-if="orgType && !builtin" label="数据范围" required>
      <el-select v-model="form.dataScope">
        <el-option v-for="option in scopes" :key="option.value" v-bind="option" />
      </el-select>
    </el-form-item>
    <el-form-item label="有效期">
      <template v-if="!builtin || orgType">
        <el-date-picker v-if="!builtin" v-model="form.startsAt" type="datetime"
                        format="YYYY-MM-DD HH:mm" value-format="YYYY-MM-DDTHH:mm:00" placeholder="立即生效" />
        <span class="separator">{{ builtin ? '立即生效，截止' : '至' }}</span>
        <el-date-picker v-model="form.endsAt" type="datetime" format="YYYY-MM-DD HH:mm"
                        value-format="YYYY-MM-DDTHH:mm:00" placeholder="永久有效" />
      </template>
      <span v-else>内置系统角色立即生效，长期有效</span>
    </el-form-item>
    <el-form-item label="授权备注">
      <el-input v-model="form.remark" type="textarea" :rows="2" maxlength="200" show-word-limit />
    </el-form-item>
  </el-form>
</template>

<style scoped>
.separator { margin: 0 10px; color: #536c84 }
:deep(.el-date-editor) { max-width: 100% }
</style>

<template>
  <el-popover v-model:visible="visible" trigger="click" placement="bottom-end" :width="320" @show="refresh">
    <template #reference>
      <button class="switcher" type="button" aria-label="查看或切换工作组织">
        <el-icon><OfficeBuilding /></el-icon>
        <span>{{ store.workOrganization?.orgName || '选择工作组织' }}</span>
        <el-icon><ArrowDown /></el-icon>
      </button>
    </template>
    <div v-loading="busy" class="panel">
      <div>主要组织　{{ primary?.orgName || '未指定' }}</div>
      <div>生效组织角色　{{ isCustomWorkspace(store)?customNames(store):roles({ roles: context.currentRoles || [] }) }}</div>
      <el-divider />
      <strong>我的组织及可用角色</strong>
      <div class="choices">
        <button v-for="org in context.organizations" :key="org.organizationId" type="button"
                :disabled="!org.selectable || store.switching || busy" :class="{ active: org.organizationId === context.currentOrganizationId }"
                @click="choose(org)">
          <span>{{ org.orgName }} · {{ org.orgCode }}</span>
          <small>{{ org.selectable ? (org.roles?.length?roles(org):'可切换组织') : '暂无工作角色' }}</small>
          <el-icon v-if="org.organizationId === context.currentOrganizationId"><Check /></el-icon>
        </button>
      </div>
      <el-button type="primary" link @click="showWorkspace">查看组织与数据范围</el-button>
    </div>
  </el-popover>
</template>

<script setup>
import { isCustomWorkspace,customNames } from '@/permissions/custom'
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowDown, OfficeBuilding, Check } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'
import { organizationRoles as roles } from '@/utils/workOrganization'

const store = useUserStore()
const router = useRouter()
const visible = ref(false)
const busy = ref(false)
const context = computed(() => store.organizationContext || { organizations: [] })
const primary = computed(() => context.value.organizations.find(o => o.organizationId === context.value.primaryOrganizationId))

async function refresh() {
  busy.value = true
  try {
    await store.fetchInfo()
  } catch {
    visible.value = false
  } finally {
    busy.value = false
  }
}

async function choose(org) {
  if (!org.selectable || store.switching || busy.value || org.organizationId === context.value.currentOrganizationId) return
  busy.value = true
  try {
    await store.switchOrganization(org.organizationId)
    visible.value = false
    ElMessage.success('已切换至' + org.orgName)
  } catch {
    await refresh()
  } finally {
    busy.value = false
  }
}

function showWorkspace() {
  visible.value = false
  router.push(isCustomWorkspace(store)?'/custom/access':'/workspace')
}
</script>

<style scoped>
.switcher, .choices button {
  color: var(--brand-700);
  background: var(--brand-50);
  border: 0;
  border-radius: 8px;
  cursor: pointer;
  font: inherit;
}
.switcher { display: flex; align-items: center; gap: 6px; padding: 8px 10px; font-size: 13px; }
.switcher span { white-space: nowrap; overflow: hidden; text-overflow: ellipsis; max-width: 132px; }
.panel { display: grid; gap: 9px; overflow-wrap: anywhere; }
.panel .el-divider { margin: 4px 0; }
.choices { display: grid; gap: 4px; max-height: 300px; overflow: auto; }
.choices button { position: relative; text-align: left; padding: 9px 30px 9px 10px; background: transparent; color: #334155; }
.choices button.active, .choices button:hover { background: var(--brand-50); color: var(--brand-700); }
.choices button:disabled { color: #8b99ab; cursor: not-allowed; }
.choices small { display: block; margin-top: 3px; }
.choices .el-icon { position: absolute; right: 10px; top: 36%; }
@media (max-width: 820px) { .switcher span { max-width: 76px; } }
</style>

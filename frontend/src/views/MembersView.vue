<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import Button from 'primevue/button'
import Dialog from 'primevue/dialog'
import InputText from 'primevue/inputtext'
import Select from 'primevue/select'
import { useConfirm } from 'primevue/useconfirm'
import { useToast } from 'primevue/usetoast'
import { useAuthStore } from '@/stores/auth'
import { addMember, listMembers, removeMember, updateMemberRole } from '@/services/members'
import {
  extractErrorMessage,
  extractFieldErrors,
  formatDate,
  initials,
  roleLabel,
  roleTone,
  ROLE_DESCRIPTIONS,
} from '@/utils/format'

const auth = useAuthStore()
const toast = useToast()
const confirm = useConfirm()

const allRoleOptions = [
  { label: 'Proprietário', value: 'OWNER', description: ROLE_DESCRIPTIONS.OWNER },
  { label: 'Administrador', value: 'ADMIN', description: ROLE_DESCRIPTIONS.ADMIN },
  { label: 'Operador', value: 'OPERATOR', description: ROLE_DESCRIPTIONS.OPERATOR },
]

const members = ref([])
const loading = ref(false)
const loaded = ref(false)
const errorMessage = ref('')

const addVisible = ref(false)
const addForm = reactive({ email: '', role: 'OPERATOR' })
const addErrors = reactive({ email: '', role: '' })
const addGeneralError = ref('')
const adding = ref(false)

const roleVisible = ref(false)
const roleTarget = ref(null)
const roleValue = ref('OPERATOR')
const roleError = ref('')
const roleSaving = ref(false)

const addRoleOptions = computed(() =>
  auth.isOwner ? allRoleOptions : allRoleOptions.filter((option) => option.value !== 'OWNER'),
)
const selectedAddRoleDescription = computed(
  () => allRoleOptions.find((option) => option.value === addForm.role)?.description || '',
)
const selectedEditRoleDescription = computed(
  () => allRoleOptions.find((option) => option.value === roleValue.value)?.description || '',
)
const editRoleOptions = computed(() =>
  auth.isOwner ? allRoleOptions : allRoleOptions.filter((option) => option.value !== 'OWNER'),
)

const guideRoles = [
  { role: 'OWNER', description: ROLE_DESCRIPTIONS.OWNER },
  { role: 'ADMIN', description: ROLE_DESCRIPTIONS.ADMIN },
  { role: 'OPERATOR', description: ROLE_DESCRIPTIONS.OPERATOR },
]

async function load() {
  loading.value = true
  errorMessage.value = ''
  try {
    members.value = await listMembers()
    loaded.value = true
  } catch (error) {
    errorMessage.value = extractErrorMessage(error, 'Não foi possível carregar os membros.')
  } finally {
    loading.value = false
  }
}

function canManage(member) {
  return auth.isOwner || member.role !== 'OWNER'
}

function isSelf(member) {
  return member.userId === auth.user?.id
}

function openAdd() {
  addForm.email = ''
  addForm.role = 'OPERATOR'
  addErrors.email = ''
  addErrors.role = ''
  addGeneralError.value = ''
  addVisible.value = true
}

function closeAdd() {
  if (!adding.value) addVisible.value = false
}

async function submitAdd() {
  addGeneralError.value = ''
  addErrors.email = ''
  addErrors.role = ''
  const email = addForm.email.trim()
  if (!email) {
    addErrors.email = 'Informe o e-mail do usuário.'
  } else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
    addErrors.email = 'Informe um e-mail válido.'
  }
  if (!addForm.role) addErrors.role = 'Selecione um perfil.'
  if (addErrors.email || addErrors.role || adding.value) return

  adding.value = true
  try {
    const created = await addMember({ email, role: addForm.role })
    toast.add({
      severity: 'success',
      summary: 'Membro adicionado',
      detail: `${created.userName} agora é ${roleLabel(created.role)} nesta empresa.`,
      life: 3500,
    })
    addVisible.value = false
    await load()
  } catch (error) {
    const fieldErrors = extractFieldErrors(error)
    if (fieldErrors.email) addErrors.email = fieldErrors.email
    if (fieldErrors.role) addErrors.role = fieldErrors.role
    if (!fieldErrors.email && !fieldErrors.role) {
      addGeneralError.value = extractErrorMessage(error, 'Não foi possível adicionar o membro.')
    }
  } finally {
    adding.value = false
  }
}

function openRole(member) {
  roleTarget.value = member
  roleValue.value = member.role
  roleError.value = ''
  roleVisible.value = true
}

function closeRole() {
  if (!roleSaving.value) roleVisible.value = false
}

async function submitRole() {
  if (!roleTarget.value || roleSaving.value) return
  if (roleValue.value === roleTarget.value.role) {
    roleVisible.value = false
    return
  }
  roleSaving.value = true
  roleError.value = ''
  try {
    const updated = await updateMemberRole(roleTarget.value.id, roleValue.value)
    toast.add({
      severity: 'success',
      summary: 'Perfil atualizado',
      detail: `${updated.userName} agora é ${roleLabel(updated.role)}.`,
      life: 3500,
    })
    roleVisible.value = false
    await load()
  } catch (error) {
    roleError.value = extractErrorMessage(error, 'Não foi possível alterar o perfil.')
  } finally {
    roleSaving.value = false
  }
}

function askRemove(member) {
  confirm.require({
    header: 'Remover membro',
    icon: 'pi pi-exclamation-triangle',
    message: `Remover ${member.userName} de ${auth.activeCompany.name}? O acesso dessa pessoa à empresa será revogado imediatamente.`,
    rejectProps: { label: 'Cancelar', severity: 'secondary', outlined: true },
    acceptProps: { label: 'Remover', severity: 'danger' },
    accept: async () => {
      try {
        await removeMember(member.id)
        toast.add({
          severity: 'success',
          summary: 'Membro removido',
          detail: `${member.userName} não possui mais acesso a esta empresa.`,
          life: 3500,
        })
        await load()
      } catch (error) {
        toast.add({
          severity: 'error',
          summary: 'Não foi possível remover o membro',
          detail: extractErrorMessage(error),
          life: 4500,
        })
      }
    },
  })
}

onMounted(load)
</script>

<template>
  <div class="page-stack">
    <section class="card role-guide" aria-label="Perfis de acesso">
      <div v-for="item in guideRoles" :key="item.role" class="role-guide-item">
        <span class="badge" :class="roleTone(item.role)">{{ roleLabel(item.role) }}</span>
        <span>{{ item.description }}</span>
      </div>
    </section>

    <section class="toolbar-card">
      <div class="toolbar-info">
        <h2 class="card-title">Equipe da empresa</h2>
        <p class="card-sub">
          {{ members.length }} {{ members.length === 1 ? 'membro ativo' : 'membros ativos' }} em
          {{ auth.activeCompany?.name }}.
        </p>
      </div>
      <Button label="Adicionar membro" icon="pi pi-user-plus" @click="openAdd" />
    </section>

    <div v-if="errorMessage" class="form-alert form-alert--error" role="alert">
      <i class="pi pi-exclamation-circle" aria-hidden="true"></i>
      <span>{{ errorMessage }}</span>
      <Button label="Tentar novamente" size="small" severity="secondary" text @click="load" />
    </div>

    <section class="card table-card" aria-label="Membros da empresa">
      <div v-if="!loaded && loading" class="skeleton-rows" aria-busy="true">
        <div v-for="row in 3" :key="row" class="skeleton-row">
          <span class="skeleton skeleton-cell skeleton-cell--lg"></span>
          <span class="skeleton skeleton-cell skeleton-cell--sm"></span>
          <span class="skeleton skeleton-cell skeleton-cell--sm"></span>
        </div>
      </div>

      <div v-else-if="loaded && members.length === 0" class="empty-state">
        <span class="empty-icon"><i class="pi pi-users" aria-hidden="true"></i></span>
        <strong class="empty-title">Nenhum membro ativo</strong>
        <p class="empty-text">Adicione usuários para que eles possam acessar esta empresa.</p>
      </div>

      <template v-else-if="loaded">
        <div class="table-head">
          <div>
            <h2 class="card-title">Membros ativos</h2>
            <p class="card-sub">Gerencie quem pode acessar a empresa e com qual perfil.</p>
          </div>
          <span v-if="loading" class="loading-note"
            ><i class="pi pi-spinner pi-spin" aria-hidden="true"></i> Atualizando...</span
          >
        </div>

        <div class="table-wrap">
          <table class="data-table members-table">
            <thead>
              <tr>
                <th>Membro</th>
                <th>Perfil</th>
                <th>Desde</th>
                <th class="num">Ações</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="member in members" :key="member.id">
                <td>
                  <div class="member-cell">
                    <span class="avatar" aria-hidden="true">{{ initials(member.userName) }}</span>
                    <div class="member-info">
                      <span class="member-name">
                        {{ member.userName }}
                        <span v-if="isSelf(member)" class="self-chip">Você</span>
                      </span>
                      <span class="cell-sub">{{ member.userEmail }}</span>
                    </div>
                  </div>
                </td>
                <td>
                  <span class="badge" :class="roleTone(member.role)">{{ roleLabel(member.role) }}</span>
                </td>
                <td>{{ formatDate(member.createdAt) }}</td>
                <td class="num">
                  <div class="cell-actions">
                    <Button
                      icon="pi pi-pencil"
                      severity="secondary"
                      text
                      rounded
                      size="small"
                      aria-label="Alterar perfil"
                      v-tooltip.top="
                        canManage(member)
                          ? 'Alterar perfil'
                          : 'Apenas um Proprietário pode alterar um Proprietário'
                      "
                      :disabled="!canManage(member)"
                      @click="openRole(member)"
                    />
                    <Button
                      icon="pi pi-trash"
                      severity="secondary"
                      text
                      rounded
                      size="small"
                      aria-label="Remover membro"
                      v-tooltip.top="
                        isSelf(member)
                          ? 'Você não pode remover o próprio vínculo'
                          : canManage(member)
                            ? 'Remover membro'
                            : 'Apenas um Proprietário pode remover um Proprietário'
                      "
                      :disabled="isSelf(member) || !canManage(member)"
                      @click="askRemove(member)"
                    />
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </template>
    </section>

    <Dialog
      :visible="addVisible"
      modal
      :draggable="false"
      :closable="!adding"
      :close-on-escape="!adding"
      class="hub-dialog"
      :style="{ width: 'min(520px, calc(100vw - 24px))' }"
      @update:visible="
        (value) => {
          if (!value) closeAdd()
        }
      "
    >
      <template #header>
        <div class="dialog-title">
          <span class="dialog-icon"><i class="pi pi-user-plus" aria-hidden="true"></i></span>
          <div>
            <h3>Adicionar membro</h3>
            <p>Vincule um usuário já cadastrado a {{ auth.activeCompany?.name }}.</p>
          </div>
        </div>
      </template>

      <div v-if="addGeneralError" class="form-alert form-alert--error" role="alert">
        <i class="pi pi-exclamation-circle" aria-hidden="true"></i>
        <span>{{ addGeneralError }}</span>
      </div>

      <form class="dialog-form" novalidate @submit.prevent="submitAdd">
        <div class="field">
          <label class="field-label" for="member-email">E-mail do usuário <span class="req">*</span></label>
          <InputText
            id="member-email"
            v-model="addForm.email"
            type="email"
            placeholder="usuario@empresa.com"
            autocomplete="off"
            class="w-full"
            :invalid="Boolean(addErrors.email)"
            @update:model-value="addErrors.email = ''"
          />
          <span v-if="addErrors.email" class="field-error">{{ addErrors.email }}</span>
          <span v-else class="field-hint">A pessoa precisa já ter uma conta no ComercialHub.</span>
        </div>

        <div class="field">
          <label class="field-label" for="member-role">Perfil de acesso <span class="req">*</span></label>
          <Select
            v-model="addForm.role"
            input-id="member-role"
            :options="addRoleOptions"
            option-label="label"
            option-value="value"
            class="w-full"
            :invalid="Boolean(addErrors.role)"
            @update:model-value="addErrors.role = ''"
          >
            <template #option="{ option }">
              <div class="role-option">
                <strong>{{ option.label }}</strong>
                <small>{{ option.description }}</small>
              </div>
            </template>
          </Select>
          <span v-if="addErrors.role" class="field-error">{{ addErrors.role }}</span>
          <span v-else class="field-hint">{{ selectedAddRoleDescription }}</span>
        </div>
      </form>

      <template #footer>
        <Button label="Cancelar" severity="secondary" text :disabled="adding" @click="closeAdd" />
        <Button label="Adicionar membro" icon="pi pi-user-plus" :loading="adding" @click="submitAdd" />
      </template>
    </Dialog>

    <Dialog
      :visible="roleVisible"
      modal
      :draggable="false"
      :closable="!roleSaving"
      :close-on-escape="!roleSaving"
      class="hub-dialog"
      :style="{ width: 'min(500px, calc(100vw - 24px))' }"
      @update:visible="
        (value) => {
          if (!value) closeRole()
        }
      "
    >
      <template #header>
        <div class="dialog-title">
          <span class="dialog-icon"><i class="pi pi-shield" aria-hidden="true"></i></span>
          <div>
            <h3>Alterar perfil</h3>
            <p>A mudança de permissões vale imediatamente para o usuário.</p>
          </div>
        </div>
      </template>

      <div v-if="roleTarget" class="role-target">
        <span class="avatar" aria-hidden="true">{{ initials(roleTarget.userName) }}</span>
        <div class="member-info">
          <span class="member-name">{{ roleTarget.userName }}</span>
          <span class="cell-sub">{{ roleTarget.userEmail }}</span>
        </div>
        <span class="badge" :class="roleTone(roleTarget.role)">{{ roleLabel(roleTarget.role) }}</span>
      </div>

      <div v-if="roleError" class="form-alert form-alert--error" role="alert">
        <i class="pi pi-exclamation-circle" aria-hidden="true"></i>
        <span>{{ roleError }}</span>
      </div>

      <form class="dialog-form" novalidate @submit.prevent="submitRole">
        <div class="field">
          <label class="field-label" for="edit-role">Novo perfil</label>
          <Select
            v-model="roleValue"
            input-id="edit-role"
            :options="editRoleOptions"
            option-label="label"
            option-value="value"
            class="w-full"
          >
            <template #option="{ option }">
              <div class="role-option">
                <strong>{{ option.label }}</strong>
                <small>{{ option.description }}</small>
              </div>
            </template>
          </Select>
          <span class="field-hint">{{ selectedEditRoleDescription }}</span>
        </div>
      </form>

      <template #footer>
        <Button label="Cancelar" severity="secondary" text :disabled="roleSaving" @click="closeRole" />
        <Button label="Salvar perfil" icon="pi pi-check" :loading="roleSaving" @click="submitRole" />
      </template>
    </Dialog>
  </div>
</template>

<style scoped>
.role-guide {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
  padding: 16px 20px;
}
.role-guide-item {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 6px;
  font-size: 12.5px;
  line-height: 1.45;
  color: var(--hub-muted);
}
.toolbar-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  flex-wrap: wrap;
  padding: 16px 20px;
  background: #fff;
  border: 1px solid var(--hub-border);
  border-radius: 14px;
  box-shadow: var(--hub-shadow-sm);
}
.toolbar-info .card-sub {
  margin-top: 2px;
}
.table-card {
  overflow: hidden;
}
.table-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 18px 20px;
  flex-wrap: wrap;
}
.members-table {
  min-width: 680px;
}
.member-cell {
  display: flex;
  align-items: center;
  gap: 11px;
  min-width: 200px;
}
.member-info {
  display: flex;
  flex-direction: column;
  gap: 1px;
  min-width: 0;
}
.member-name {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 13.5px;
  font-weight: 600;
  color: var(--hub-text);
}
.self-chip {
  padding: 1px 6px;
  border-radius: 999px;
  background: #eff6ff;
  border: 1px solid #bfdbfe;
  color: #1d4ed8;
  font-size: 10px;
  font-weight: 600;
  text-transform: uppercase;
  letter-spacing: 0.04em;
}
.cell-actions {
  display: inline-flex;
  gap: 2px;
  justify-content: flex-end;
}
.dialog-form {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding-top: 4px;
}
.role-option {
  display: flex;
  flex-direction: column;
  gap: 1px;
  padding: 3px 0;
}
.role-option strong {
  font-size: 13px;
  font-weight: 600;
  color: var(--hub-text);
}
.role-option small {
  font-size: 11.5px;
  line-height: 1.35;
  color: var(--hub-muted);
  white-space: normal;
}
.role-target {
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 11px 12px;
  margin-bottom: 14px;
  border-radius: 12px;
  background: #f8fafc;
  border: 1px solid var(--hub-border);
}
.role-target .member-info {
  flex: 1;
}

.skeleton-rows {
  padding: 22px 20px;
  display: flex;
  flex-direction: column;
  gap: 18px;
}
.skeleton-row {
  display: grid;
  grid-template-columns: 2fr 1fr 1fr;
  gap: 18px;
  align-items: center;
}
.skeleton-cell {
  height: 16px;
}
.skeleton-cell--lg {
  height: 34px;
  max-width: 280px;
}
.skeleton-cell--sm {
  max-width: 100px;
}

@media (max-width: 860px) {
  .role-guide {
    grid-template-columns: 1fr;
    gap: 12px;
  }
  .role-guide-item {
    flex-direction: row;
    align-items: center;
    gap: 10px;
  }
  .role-guide-item .badge {
    flex: none;
  }
}
@media (max-width: 640px) {
  .toolbar-card > .p-button {
    width: 100%;
  }
}
</style>

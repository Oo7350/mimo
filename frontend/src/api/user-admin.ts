import request from "./request";

/**
 * 账号管理（v2.22.38）：停用 / 恢复 / 删除。
 *
 * 后端在 `/api/admin/users`，管理范围由后端判定（系统管理员管全部，团队管理员管自己团队里的人）。
 * 前端拿到 `manageable` 只用来决定"按钮显不显示"，**不是权限本身** ——
 * 后端每一个动作都会再判一次，藏按钮只是别让人点了白点。
 */
export interface AdminUserVO {
  id: number
  username: string
  email: string
  avatar?: string
  role?: string
  /** ACTIVE / DISABLED */
  status: string
  disabledAt?: string
  disabledReason?: string
  createdAt?: string
  /** 是不是系统管理员（含 RBAC 授权）—— 决定"停用"是不是危险操作 */
  systemAdmin: boolean
  teamCount: number
  projectCount: number
  /** 他手上还没做完的工作项（判据同看板：没进终态列） */
  openIssueCount: number
  /** 他是几个团队的群主 / 几个项目的负责人 —— 不为 0 就删不掉，必须先转交 */
  ownedTeamCount: number
  ownedTeams?: { id: number; name: string }[]
  ownedProjectCount: number
  manageable: boolean
}

export interface DeleteUserResult {
  userId: number
  username: string
  unassignedIssueCount: number
  removedTeamCount: number
  removedProjectCount: number
  /** 删完之后"还留着什么"（评论、工时、聊天、审计…），要如实告诉用户 */
  keptHistory: string[]
}

export interface ListParams {
  keyword?: string
  status?: string
  page?: number
  size?: number
}

export function listUsers(params: ListParams) {
  return request.get("/admin/users", { params })
}

export function getUser(id: number) {
  return request.get(`/admin/users/${id}`)
}

export function disableUser(id: number, reason?: string) {
  return request.put(`/admin/users/${id}/disable`, { reason })
}

export function enableUser(id: number) {
  return request.put(`/admin/users/${id}/enable`)
}

export function deleteUser(id: number, force = false) {
  return request.delete(`/admin/users/${id}`, { params: { force } })
}

/** 自助注销：本人 + 密码确认 */
export function deleteMyAccount(password: string, force = false) {
  return request.delete("/user/account", { data: { password, force } })
}

/** 离职交接的结果（v2.22.39）：界面要如实说出"转了几个、补进几个项目" */
export interface HandoverResult {
  fromUserId: number
  toUserId: number
  fromUsername: string
  toUsername: string
  movedIssueCount: number
  /** 为了让接手人看得见那些活，额外加进去的项目数 */
  addedProjectCount: number
  movedProjectMemberCount: number
  movedTeamMemberCount: number
  projectNames: string[]
}

/**
 * 离职交接（v2.22.39）：把他名下**所有项目里**未完成的工作项一次性转给接手人。
 *
 * 接手人不在那些项目里时后端会**自动把他加进项目成员** —— 从 v2.22.37 起
 * "能不能进项目"看的就是成员表，不加进去他连卡都看不到，交接就成了空转。
 */
export function handoverUser(
  id: number,
  body: { toUserId: number; moveIssues?: boolean; moveMemberships?: boolean }
) {
  return request.post(`/admin/users/${id}/handover`, body)
}

/**
 * 转交项目负责人（v2.22.38）。删除账号时"他还是项目负责人"是拒绝的理由，
 * 所以必须给出这条路，否则账号就被钉死在"删不掉"。
 */
export function transferProjectOwner(projectId: number, newOwnerId: number) {
  return request.put(`/projects/${projectId}/transfer-owner`, null, {
    params: { newOwnerId },
  })
}

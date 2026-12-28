import request from "./request";

// 导航、项目列表和命令面板同时挂载时，共享本次请求，不缓存结果。
let pendingProjects: ReturnType<typeof request.get<any>> | undefined;
let pendingSession: string | null;
export function getMyProjects() {
  const session = localStorage.getItem("token");
  if (!pendingProjects || pendingSession !== session) {
    pendingSession = session;
    const fetch = request.get("/projects/my").finally(() => {
      if (pendingProjects === fetch) pendingProjects = undefined;
    });
    pendingProjects = fetch;
  }
  return pendingProjects;
}

export function getProjectById(id: number) {
  return request.get(`/projects/${id}`);
}

export function getProjectsByTeam(teamId: number) {
  return request.get(`/projects/team/${teamId}`);
}

export function createProject(data: { name: string; key: string; description?: string; template?: string; teamId: number }) {
  return request.post("/projects", data);
}

// ═══════════════════════════════════════════════════════════════════
// 项目成员（v2.22.35）
// 以前只有 addProjectMember 一个函数，而且界面上一次都没调用过 ——
// 也就是说「项目里有谁」这件事在 UI 上根本不存在。这里把列表/添加/移除/改角色补齐。
// ═══════════════════════════════════════════════════════════════════

export interface ProjectMemberVO {
  userId: number;
  username: string;
  role: string; // ROLE_ADMIN / ROLE_MEMBER
  joinedAt?: string;
  owner: boolean;
  teamAdmin: boolean;
  openIssueCount: number;
}

export function getProjectMembers(projectId: number) {
  return request.get<ProjectMemberVO[]>(`/projects/${projectId}/members`);
}

export function addProjectMember(projectId: number, userId: number, role?: string) {
  return request.post(`/projects/${projectId}/members`, { userId, role });
}

/** 移除成员：他手上还有未完成工作项时后端会给 409，带 force=true 才会连带把那些工作项改派为未指派。 */
export function removeProjectMember(projectId: number, userId: number, force = false) {
  return request.delete(`/projects/${projectId}/members/${userId}`, { params: force ? { force: true } : {} });
}

export function updateProjectMemberRole(projectId: number, userId: number, role: string) {
  return request.put(`/projects/${projectId}/members/${userId}/role`, { role });
}

export function deleteProject(projectId: number) {
  return request.delete(`/projects/${projectId}`);
}

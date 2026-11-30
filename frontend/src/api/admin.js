import request from './request'

/**
 * 管理员：建账号并加入项目。
 * data: { username, displayName, password, role, projectId }
 * 返回：新成员的 id
 *
 * 只有 ADMIN 能调用，其他角色会收到 403。
 */
export const createMember = (data) => request.post('/admin/members', data)

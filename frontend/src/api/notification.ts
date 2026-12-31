import request from "./request";

export function getNotifications(limit = 20) {
  return request.get("/notifications", { params: { limit } });
}

export function getUnreadCount() {
  return request.get("/notifications/unread-count");
}

export function markRead(id: number) {
  return request.put(`/notifications/${id}/read`);
}

export function markAllRead() {
  return request.put("/notifications/read-all");
}

export function createNotification(data: { userId: number; type: string; title: string; content: string; relatedId?: number; relatedType?: string }) {
  return request.post("/notifications", data);
}

export interface ReminderItem {
  id: number
  kind: 'TASK' | 'REVIEW'
  title: string
  code: string
  project: string
  reason: string
  recipientId: number | null
  recipient: string | null
  lastSent: string | null
  reminderId?: number | null
  acknowledgedAt?: string | null
  canAcknowledge: boolean
  previousReview: boolean
  canRemind: boolean
  resolved: boolean
}

export function getDeliveryQueue() {
  return request.get<ReminderItem[]>('/notifications/risks')
}

export function sendReminder(row: ReminderItem) {
  return request.post<boolean>(`/notifications/risks/${row.id}/${row.kind}`, null, {
    params: { recipientId: row.recipientId },
  })
}

export function acknowledgeReminder(row: ReminderItem) {
  return request.post<boolean>(`/notifications/risks/${row.id}/${row.kind}/acknowledge`, null, {
    params: { reminderId: row.reminderId },
  })
}

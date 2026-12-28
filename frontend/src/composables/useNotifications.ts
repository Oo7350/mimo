import { ref, watch } from "vue";
import { getNotifications, getUnreadCount, markRead, markAllRead } from "@/api/notification";
import { wasReported } from "@/api/request";
import { useWebSocket } from "@/composables/useWebSocket";
import { useUserStore } from "@/store/user";

export function useNotifications() {
  const { subscribe, unsubscribe } = useWebSocket();
  const userStore = useUserStore();
  const unreadCount = ref(0);
  const notifications = ref<any[]>([]);
  const loading = ref(false);
  const failed = ref(false);
  let listVersion = 0;
  let countVersion = 0;

  async function fetchUnreadCount() {
    const version = ++countVersion;
    try {
      const res = await getUnreadCount();
      if (version === countVersion) unreadCount.value = res.data?.count ?? 0;
    } catch (error) {
      if (!wasReported(error)) throw error;
    }
  }

  async function fetchNotifications() {
    const version = ++listVersion;
    loading.value = true;
    failed.value = false;
    try {
      const res = await getNotifications(20);
      if (version === listVersion) notifications.value = res.data || [];
    } catch (error) {
      if (version === listVersion) failed.value = true;
      if (!wasReported(error)) throw error;
    } finally {
      if (version === listVersion) loading.value = false;
    }
  }

  // 刷新时用户资料异步到达。按账号订阅，切换账号和卸载时释放旧订阅。
  watch(() => userStore.userInfo?.id, (id, _, cleanup) => {
    notifications.value = [];
    unreadCount.value = 0;
    if (!id) return;
    const topic = '/topic/notifications/' + id;
    let timer: ReturnType<typeof setTimeout>;
    subscribe(topic, () => {
      // 广播不一定带数据库主键。一次突发更新只回源一次，避免假 ID 和重复计数。
      clearTimeout(timer);
      timer = setTimeout(() => {
        void fetchUnreadCount();
        void fetchNotifications();
      }, 180);
    });
    void fetchUnreadCount();
    cleanup(() => {
      clearTimeout(timer);
      unsubscribe(topic);
      countVersion++;
      listVersion++;
    });
  }, { immediate: true });

  async function mark(id?: number) {
    const account = userStore.userInfo?.id;
    try {
      if (id === undefined) await markAllRead();
      else await markRead(id);
      if (account !== userStore.userInfo?.id) return;
      notifications.value.forEach(n => {
        if (id === undefined || n.id === id) n.isRead = 1;
      });
      await fetchUnreadCount();
    } catch (error) {
      if (!wasReported(error)) throw error;
    }
  }

  return {
    unreadCount, notifications, loading, failed, fetchUnreadCount, fetchNotifications,
    handleMarkRead: (id: number) => mark(id),
    handleMarkAllRead: () => mark(),
  };
}

import { ref, watch } from "vue";
import { getNotifications, getUnreadCount, markRead, markAllRead } from "@/api/notification";
import { wasReported } from "@/api/request";
import { useWebSocket } from "@/composables/useWebSocket";
import { useUserStore } from "@/store/user";

export function useNotifications() {
  const { subscribe, unsubscribe, connected } = useWebSocket();
  const userStore = useUserStore();
  const unreadCount = ref(0);
  const notifications = ref<any[]>([]);
  const loading = ref(false);
  const failed = ref(false);
  const marking = ref(false);
  const limit = ref(20);
  const revision = ref(0);
  let listVersion = 0;
  let countVersion = 0;
  let refreshAfterMark = false;

  async function fetchUnreadCount() {
    const version = ++countVersion;
    try {
      const res = await getUnreadCount();
      if (version === countVersion) unreadCount.value = res.data?.count ?? 0;
    } catch (error) {
      if (!wasReported(error)) throw error;
    }
  }

  async function fetchNotifications(background = false) {
    const version = ++listVersion;
    loading.value = !background || !notifications.value.length;
    failed.value = false;
    try {
      const res = await getNotifications(limit.value);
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
    limit.value = 20;
    marking.value = false;
    refreshAfterMark = false;
    failed.value = loading.value = false;
    unreadCount.value = 0;
    if (!id) return;
    const topic = '/topic/notifications/' + id;
    let timer: ReturnType<typeof setTimeout>;
    let queueChanged = false;
    const refresh = () => {
      // 广播不一定带数据库主键。一次突发更新只回源一次，避免假 ID 和重复计数。
      clearTimeout(timer);
      timer = setTimeout(() => {
        if (queueChanged) {
          revision.value++;
          queueChanged = false;
        }
        if (marking.value) {
          refreshAfterMark = true;
          return;
        }
        void fetchUnreadCount();
        void fetchNotifications(true);
      }, 180);
    };
    subscribe(topic, event => {
      if (event?.type !== "NOTIFICATION_READ") queueChanged = true;
      refresh();
    });
    const stop = watch(connected, online => {
      if (online) { queueChanged = true; refresh(); }
    });
    void fetchUnreadCount();
    cleanup(() => {
      stop();
      clearTimeout(timer);
      unsubscribe(topic);
      countVersion++;
      listVersion++;
    });
  }, { immediate: true });

  // undefined 只用于明确点击「全部已读」。按选择逐条提交，失败后停止并保留剩余项。
  async function mark(ids?: number[]) {
    const account = userStore.userInfo?.id;
    if (!account || marking.value || ids?.length === 0) return;
    marking.value = true;
    try {
      if (ids === undefined) {
        await markAllRead();
        if (account === userStore.userInfo?.id) await fetchNotifications();
      } else {
        for (const id of new Set(ids)) {
          if (userStore.userInfo?.id !== account) return;
          await markRead(id);
          if (userStore.userInfo?.id !== account) return;
          const item = notifications.value.find(n => n.id === id);
          if (item) item.isRead = 1;
        }
      }
    } catch (error) {
      if (!wasReported(error)) throw error;
    } finally {
      if (userStore.userInfo?.id === account) {
        marking.value = false;
        if (loading.value || refreshAfterMark) {
          refreshAfterMark = false;
          void fetchNotifications();
        }
        await fetchUnreadCount();
      }
    }
  }

  function loadMore() {
    if (loading.value || limit.value >= 200) return;
    limit.value = Math.min(200, limit.value + 20);
    return fetchNotifications();
  }

  return {
    unreadCount, notifications, revision, loading, failed, marking, limit, loadMore,
    fetchUnreadCount, fetchNotifications,
    handleMarkRead: (id: number) => mark([id]),
    handleMarkSelected: (ids: number[]) => mark(ids),
    handleMarkAllRead: () => mark(),
  };
}

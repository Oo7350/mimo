import { ref, onUnmounted } from "vue";
import SockJS from "sockjs-client";
import { Client, IFrame } from "@stomp/stompjs";


const connected = ref(false);
let stompClient: Client | null = null;
const subscriptions: Map<string, any> = new Map();

type Listener = (payload: any) => void;
const listeners = new Map<string, Set<Listener>>();
let connectPromise: Promise<void> | null = null;

export function useWebSocket() {
  const owned = new Map<string, Listener>();

  function connect() {
    if (stompClient?.active) return Promise.resolve();
    if (connectPromise) return connectPromise; // 防止重复连接

    const token = localStorage.getItem("token");
    if (!token) return Promise.resolve();

    connectPromise = new Promise<void>((resolve) => {
      try {
        const client = new Client({
          webSocketFactory: () => new SockJS("/api/ws") as any,
          connectHeaders: {
            Authorization: `Bearer ${token}`,
          },
          debug: () => {},
          reconnectDelay: 5000,
          heartbeatIncoming: 10000,
          heartbeatOutgoing: 10000,
          onConnect: (_frame: IFrame) => {
            if (client !== stompClient) return;
            subscriptions.clear();
            for (const topic of listeners.keys()) doSubscribe(topic);
            connected.value = true;
            resolve();
          },
          onStompError: (frame: IFrame) => {
            console.warn("[WS] STOMP error:", frame.headers["message"]);
            if (client === stompClient) connected.value = false;
            resolve(); // 即使错误也 resolve，避免永久挂起
          },
          onWebSocketClose: () => {
            if (client === stompClient) connected.value = false;
          },
          onDisconnect: () => {
            if (client === stompClient) connected.value = false;
          },
        });
        stompClient = client;
        client.activate();
      } catch (e) {
        console.error("[WS] Failed to create STOMP client:", e);
        resolve();
      }
    });

    return connectPromise;
  }

  /** 实际执行订阅（仅在已连接状态下调用） */
  function doSubscribe(destination: string) {
    if (!stompClient || !stompClient.active) return;
    if (subscriptions.has(destination)) return;

    try {
      const sub = stompClient.subscribe(destination, (message) => {
        let body;
        try { body = JSON.parse(message.body); }
        catch (error) { console.warn("[WS] Invalid message", destination, error); return; }
        for (const listener of listeners.get(destination) || []) {
          try { listener(body); }
          catch (error) { console.error("[WS] Listener failed", destination, error); }
        }
      });
      subscriptions.set(destination, sub);
    } catch (e) {
      console.warn("[WS] Subscribe failed:", destination, e);
    }
  }

  // One broker subscription per topic. Each component owns only its own listener.
  function subscribe(destination: string, callback: Listener) {
    const group = listeners.get(destination) || new Set<Listener>();
    const previous = owned.get(destination);
    if (previous) group.delete(previous);
    group.add(callback);
    listeners.set(destination, group);
    owned.set(destination, callback);
    if (connected.value) doSubscribe(destination);
    else void connect();
  }

  function unsubscribe(destination: string) {
    const callback = owned.get(destination);
    if (!callback) return;
    owned.delete(destination);
    const group = listeners.get(destination);
    if (!group?.delete(callback) || group.size) return;
    listeners.delete(destination);
    const sub = subscriptions.get(destination);
    subscriptions.delete(destination);
    if (sub && connected.value) sub.unsubscribe();
  }

  function disconnect() {
    listeners.clear();
    subscriptions.forEach((sub) => { try { sub.unsubscribe(); } catch {} });
    subscriptions.clear();
    if (stompClient?.active) {
      stompClient.deactivate();
    }
    stompClient = null;
    connected.value = false;
    connectPromise = null;
  }

  onUnmounted(() => {
    for (const topic of owned.keys()) unsubscribe(topic);
  });

  return {
    connected,
    connect,
    subscribe,
    unsubscribe,
    disconnect,
  };
}

import { useEffect, useRef, useState } from "react";

export function useMatchSocket(
  matchKey,
  { onBall, onCommentary, onChat, onInningsSummary },
) {
  const [status, setStatus] = useState("connecting"); // connecting | live | reconnecting
  const lastSeqRef = useRef(0);
  const handlersRef = useRef({
    onBall,
    onCommentary,
    onChat,
    onInningsSummary,
  });

  useEffect(() => {
    handlersRef.current = { onBall, onCommentary, onChat, onInningsSummary };
  }, [onBall, onCommentary, onChat, onInningsSummary]);

  useEffect(() => {
    let ws;
    let reconnectTimer;
    let unmounted = false;
    let attempt = 0;

    function connect() {
      if (unmounted) return;
      setStatus(attempt === 0 ? "connecting" : "reconnecting");

      const configuredWsUrl = (import.meta.env.VITE_WS_URL || "").replace(
        /\/+$/,
        "",
      );
      const protocol = window.location.protocol === "https:" ? "wss" : "ws";
      const wsEndpoint = configuredWsUrl
        ? configuredWsUrl.endsWith("/ws")
          ? configuredWsUrl
          : `${configuredWsUrl}/ws`
        : `${protocol}://${window.location.host}/ws`;

      const url = `${wsEndpoint}?matchId=${encodeURIComponent(
        matchKey,
      )}&since=${lastSeqRef.current}`;

      ws = new WebSocket(url);

      ws.onopen = () => {
        if (unmounted) {
          ws.close();
          return;
        }
        attempt = 0;
        setStatus("live");
      };

      ws.onmessage = (event) => {
        try {
          const msg = JSON.parse(event.data);
          if (msg.type === "ball") {
            const seq = msg.seq ?? msg.ball?.seq ?? 0;
            if (seq > lastSeqRef.current) {
              lastSeqRef.current = seq;
            }
            handlersRef.current.onBall?.(msg.ball || msg);
          } else if (msg.type === "commentary") {
            handlersRef.current.onCommentary?.(msg.seq, msg.commentary);
          } else if (msg.type === "chat") {
            handlersRef.current.onChat?.(msg.chat);
          } else if (msg.type === "innings_summary") {
            handlersRef.current.onInningsSummary?.(msg.summary || msg);
          }
        } catch {
          // ignore malformed frames
        }
      };

      ws.onclose = () => {
        if (unmounted) return;
        setStatus("reconnecting");
        const delay = Math.min(1000 * 2 ** attempt, 8000);
        attempt += 1;
        reconnectTimer = setTimeout(connect, delay);
      };

      ws.onerror = () => {
        if (ws.readyState === WebSocket.OPEN) {
          ws.close();
        }
      };
    }

    connect();

    return () => {
      unmounted = true;
      clearTimeout(reconnectTimer);
      if (ws) {
        if (ws.readyState === WebSocket.OPEN) {
          ws.close();
        } else if (ws.readyState === WebSocket.CONNECTING) {
          ws.onopen = () => ws.close();
        }
      }
    };
  }, [matchKey]);

  return { status };
}

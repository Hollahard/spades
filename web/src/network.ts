import type {
  BoothAuthResponse,
  Card,
  DisconnectPolicy,
  PlayerPosition,
  RoomHouseRules,
  RoomLobbyState,
  SanitizedTableState,
  SeatMode,
  WireBid
} from "./types";

export type SocketEvent =
  | { type: "connected" }
  | { type: "room_updated"; room: RoomLobbyState; yourSeat: PlayerPosition; reconnectToken: string }
  | { type: "table_state_sync"; table: SanitizedTableState }
  | { type: "action_rejected"; code: string; message: string }
  | { type: "toast"; message: string }
  | { type: "left_room" }
  | { type: "disconnected"; reason: string; clean: boolean };

export function formatFriendlyError(raw: string): string {
  const lower = raw.toLowerCase();
  if (lower.includes("code=53") || lower.includes("abort") || lower.includes("nsposix")) {
    return "Connection paused while switching apps. Tap Reconnect to jump back in.";
  }
  if (lower.includes("timeout") || lower.includes("timed out")) {
    return "Server is waking up or timed out. Give it a moment and try again.";
  }
  if (lower.includes("failed to fetch") || lower.includes("networkerror")) {
    return "Cannot reach game server right now. Check your connection and try again.";
  }
  if (lower.includes("401") || lower.includes("unauthorized")) {
    return "Booth session expired. Re-enter your display name to continue.";
  }
  return raw.slice(0, 140);
}

export function defaultServerOrigin(): string {
  const loc = window.location;
  if (loc.hostname === "localhost" || loc.hostname === "127.0.0.1") {
    return loc.origin; // Vite proxy routes /auth and /ws to Render
  }
  return loc.origin;
}

export class SpadesNetworkClient {
  private ws: WebSocket | null = null;
  private pingTimer: number | null = null;
  private intentionalClose = false;
  onEvent: (ev: SocketEvent) => void = () => {};

  async authenticateBooth(baseUrl: string, displayName: string, deviceId?: string): Promise<BoothAuthResponse> {
    const clean = baseUrl.replace(/\/+$/, "");
    const res = await fetch(`${clean}/auth/booth`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ displayName, deviceId: deviceId || crypto.randomUUID() })
    });
    if (!res.ok) {
      const text = await res.text();
      throw new Error(`HTTP ${res.status}: ${text || "Unable to connect"}`);
    }
    return res.json();
  }

  async refreshBooth(baseUrl: string, refreshToken: string): Promise<BoothAuthResponse> {
    const clean = baseUrl.replace(/\/+$/, "");
    const res = await fetch(`${clean}/auth/refresh`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ refreshToken })
    });
    if (!res.ok) {
      throw new Error("401 Unauthorized");
    }
    return res.json();
  }

  connect(baseUrl: string, accessToken: string): void {
    this.disconnect();
    this.intentionalClose = false;
    const clean = baseUrl.replace(/\/+$/, "");
    const wsUrl = clean.replace(/^https:\/\//, "wss://").replace(/^http:\/\//, "ws://") + "/ws/table";
    // Note: Browser WebSocket cannot set custom Authorization headers directly.
    // Pass token via Ktor's header? Wait — let's check Application.kt!
    // We'll support ?token=<accessToken> query param fallback in Application.kt too!
    const urlWithAuth = `${wsUrl}?token=${encodeURIComponent(accessToken)}`;

    const ws = new WebSocket(urlWithAuth);
    this.ws = ws;

    ws.onopen = () => {
      if (this.ws !== ws) return;
      this.startHeartbeat();
      this.onEvent({ type: "connected" });
    };

    ws.onmessage = (event) => {
      if (this.ws !== ws || typeof event.data !== "string") return;
      try {
        const msg = JSON.parse(event.data);
        switch (msg.type) {
          case "room_updated":
            this.onEvent({
              type: "room_updated",
              room: msg.room,
              yourSeat: msg.yourSeat,
              reconnectToken: msg.reconnectToken
            });
            break;
          case "table_state_sync":
            this.onEvent({ type: "table_state_sync", table: msg.table });
            break;
          case "action_rejected":
            this.onEvent({ type: "action_rejected", code: msg.code, message: msg.message });
            break;
          case "toast":
            this.onEvent({ type: "toast", message: msg.message });
            break;
          case "left_room":
            this.onEvent({ type: "left_room" });
            break;
          default:
            break;
        }
      } catch {
        // ignore malformed frame
      }
    };

    ws.onclose = (ev) => {
      if (this.ws !== ws) return;
      this.stopHeartbeat();
      const clean = this.intentionalClose || ev.code === 1000;
      const reason = clean
        ? "Client disconnect"
        : ev.code === 1008
        ? "invalid bearer token (1008)"
        : (ev.reason || "Connection dropped");
      this.ws = null;
      this.onEvent({
        type: "disconnected",
        reason,
        clean
      });
    };

    ws.onerror = () => {
      // onclose fires immediately after with code/reason
    };
  }

  private startHeartbeat(): void {
    this.stopHeartbeat();
    this.pingTimer = window.setInterval(() => {
      this.send({ type: "ping", timestampMs: Date.now() });
    }, 25000);
  }

  private stopHeartbeat(): void {
    if (this.pingTimer != null) {
      window.clearInterval(this.pingTimer);
      this.pingTimer = null;
    }
  }

  isOpen(): boolean {
    return this.ws !== null && this.ws.readyState === WebSocket.OPEN;
  }

  send(payload: Record<string, unknown>): boolean {
    if (!this.ws || this.ws.readyState !== WebSocket.OPEN) return false;
    this.ws.send(JSON.stringify(payload));
    return true;
  }

  createRoom(houseRules: RoomHouseRules, disconnectPolicy: DisconnectPolicy, passcode?: string): boolean {
    return this.send({
      type: "create_room",
      houseRules,
      disconnectPolicy,
      passcode: passcode?.trim() || null
    });
  }

  joinRoom(roomCode: string, passcode?: string): boolean {
    return this.send({
      type: "join_room",
      roomCode,
      passcode: passcode?.trim() || null
    });
  }

  claimSeat(seat: PlayerPosition): boolean {
    return this.send({ type: "claim_seat", seat });
  }

  setSeatMode(seat: PlayerPosition, mode: SeatMode): boolean {
    return this.send({ type: "set_seat_mode", seat, mode });
  }

  setDisconnectPolicy(policy: DisconnectPolicy): boolean {
    return this.send({ type: "set_disconnect_policy", policy });
  }

  forceBotTakeover(seat: PlayerPosition): boolean {
    return this.send({ type: "force_bot_takeover", seat });
  }

  startMatch(): boolean {
    return this.send({ type: "start_room_match" });
  }

  submitBid(stateSeq: number, bid: WireBid): boolean {
    return this.send({ type: "submit_bid", stateSeq, moveId: crypto.randomUUID(), bid });
  }

  playCard(stateSeq: number, card: Card): boolean {
    return this.send({ type: "play_card", stateSeq, moveId: crypto.randomUUID(), card });
  }

  nextRound(): boolean {
    return this.send({ type: "next_round" });
  }

  rematch(): boolean {
    return this.send({ type: "rematch" });
  }

  reconnectSession(roomCode: string, reconnectToken: string): boolean {
    return this.send({ type: "reconnect_session", roomCode, reconnectToken });
  }

  leaveAndDisconnect(): void {
    if (this.ws && this.ws.readyState === WebSocket.OPEN) {
      this.send({ type: "leave_room" });
    }
    this.disconnect();
  }

  disconnect(): void {
    this.intentionalClose = true;
    this.stopHeartbeat();
    if (this.ws) {
      try {
        this.ws.close(1000, "Client disconnect");
      } catch {
        // ignore
      }
      this.ws = null;
    }
  }
}

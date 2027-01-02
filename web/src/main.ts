import "./styles.css";
import { SoundManager, detectTableTalk } from "./audio";
import {
  aiDecideBid,
  aiSelectPlay,
  applyLocalPlay,
  claimLocalTram,
  createInitialLocalGame,
  getLegalBids,
  getLegalCards,
  hasTram,
  isBlindNilAllowed,
  resolveCurrentWinner,
  resolveLocalTrick,
  sortHandAlternating,
  startNewRound,
  submitLocalBid
} from "./engine";
import { SpadesNetworkClient, defaultServerOrigin, formatFriendlyError } from "./network";
import {
  createProfile,
  deleteProfile,
  getActiveProfileId,
  loadOnlineCreds,
  loadPrefs,
  loadProfiles,
  recordMatchResult,
  saveOnlineCreds,
  savePrefs,
  setActiveProfileId
} from "./storage";
import type {
  AiDifficulty,
  AppScreen,
  Card,
  DisconnectPolicy,
  GameMode,
  GameSpeed,
  JokerMode,
  LobbyTab,
  LocalGameState,
  OnlineCredentials,
  PlayerPosition,
  PlayerProfile,
  RoomLobbyState,
  SanitizedTableState,
  SeatMode,
  TableTheme,
  Team,
  UserPreferences,
  WireBid
} from "./types";
import {
  ALL_SEATS,
  GAME_MODE_META,
  GAME_SPEED_CONFIG,
  JOKER_MODE_META,
  NEXT_SEAT,
  PARTNER_SEAT,
  PREV_SEAT,
  RANK_SHORT,
  SUIT_SYMBOL,
  TABLE_THEME_META,
  cardKey,
  formatBid,
  isJoker,
  isSameCard,
  isSpade,
  oppTeam,
  seatTeam,
  teamMembers
} from "./types";

// Register Service Worker for offline solo play & Home Screen install
if ("serviceWorker" in navigator) {
  window.addEventListener("load", () => {
    navigator.serviceWorker.register("/play/sw.js").catch(() => {});
  });
}

const sound = new SoundManager();
const net = new SpadesNetworkClient();

interface AppState {
  screen: AppScreen;
  tab: LobbyTab;
  prefs: UserPreferences;
  profiles: PlayerProfile[];
  activeProfileId: string | null;
  guestName: string;
  newProfileName: string;
  authError: string | null;
  gameModeExpanded: boolean;
  optionsExpanded: boolean;
  showRules: boolean;
  showStats: boolean;
  showSettings: boolean;
  showIosHint: boolean;

  // Online
  onlineCreds: OnlineCredentials | null;
  onlineConnected: boolean;
  onlineLoading: boolean;
  onlineError: string | null;
  onlineRoom: RoomLobbyState | null;
  onlineTable: SanitizedTableState | null;
  onlineHandleInput: string;
  joinCodeInput: string;
  joinPasscodeInput: string;
  hostPasscodeInput: string;
  disconnectPolicy: DisconnectPolicy;
  pendingInviteCode: string | null;
  mySeat: PlayerPosition;
  isOnlineMatch: boolean;
  pendingOnlineActions: Array<() => void>;

  // Gameplay UI
  localGame: LocalGameState | null;
  selectedCard: Card | null;
  selectedBidIdx: number;
  hasRevealedHand: boolean;
  isShuffling: boolean;
  isSweeping: boolean;
  trickWinner: PlayerPosition | null;
  toast: string | null;
  talkBanner: { speaker: string; line: string } | null;
  remainingSeconds: number | null;
  timerTotalSeconds: number;
  matchRecorded: boolean;
  nilAttempted: number;
  nilMade: number;
}

const params = new URLSearchParams(window.location.search);
const initialInvite = normalizeCode(params.get("code"));
const isStandalone = window.matchMedia("(display-mode: standalone)").matches || (navigator as { standalone?: boolean }).standalone === true;
const isIos = /iphone|ipad|ipod/i.test(navigator.userAgent);

const initialPrefs = loadPrefs();
sound.muted = initialPrefs.isMuted;

const state: AppState = {
  screen: initialInvite ? "LOBBY" : "WELCOME",
  tab: initialInvite ? "FRIENDS" : "LOCAL",
  prefs: initialPrefs,
  profiles: loadProfiles(),
  activeProfileId: getActiveProfileId(),
  guestName: "Guest",
  newProfileName: "",
  authError: null,
  gameModeExpanded: false,
  optionsExpanded: false,
  showRules: false,
  showStats: false,
  showSettings: false,
  showIosHint: isIos && !isStandalone,

  onlineCreds: loadOnlineCreds(),
  onlineConnected: false,
  onlineLoading: false,
  onlineError: null,
  onlineRoom: null,
  onlineTable: null,
  onlineHandleInput: loadOnlineCreds()?.displayName ?? "",
  joinCodeInput: initialInvite ?? "",
  joinPasscodeInput: "",
  hostPasscodeInput: "",
  disconnectPolicy: "AUTO_BOT_60S",
  pendingInviteCode: initialInvite,
  mySeat: "SOUTH",
  isOnlineMatch: false,
  pendingOnlineActions: [],

  localGame: null,
  selectedCard: null,
  selectedBidIdx: 0,
  hasRevealedHand: false,
  isShuffling: false,
  isSweeping: false,
  trickWinner: null,
  toast: null,
  talkBanner: null,
  remainingSeconds: null,
  timerTotalSeconds: 18,
  matchRecorded: false,
  nilAttempted: 0,
  nilMade: 0
};

let botTimer: number | null = null;
let turnInterval: number | null = null;
let shuffleTimer: number | null = null;
let toastTimer: number | null = null;
let talkTimer: number | null = null;
let activeTurnKey: string | null = null;
let autoReconnectTried = false;

// ---------- 5-Minute Screen Wake Lock (iOS Safari 16.4+ & Android Chrome) ----------
let wakeLockSentinel: { release: () => Promise<void> } | null = null;
let wakeIdleTimer: number | null = null;
const SCREEN_AWAKE_MS = 5 * 60 * 1000;

async function refreshWakeLock(): Promise<void> {
  if (document.visibilityState !== "visible") return;
  const nav = navigator as Navigator & { wakeLock?: { request: (type: "screen") => Promise<{ release: () => Promise<void> }> } };
  if (nav.wakeLock && !wakeLockSentinel) {
    try {
      wakeLockSentinel = await nav.wakeLock.request("screen");
    } catch {
      wakeLockSentinel = null;
    }
  }
  if (wakeIdleTimer != null) window.clearTimeout(wakeIdleTimer);
  wakeIdleTimer = window.setTimeout(() => {
    wakeLockSentinel?.release().catch(() => {});
    wakeLockSentinel = null;
  }, SCREEN_AWAKE_MS);
}

window.addEventListener("pointerdown", () => { void refreshWakeLock(); }, { passive: true });
window.addEventListener("keydown", () => { void refreshWakeLock(); }, { passive: true });
void refreshWakeLock();

function normalizeCode(raw: string | null | undefined): string | null {
  if (!raw) return null;
  const clean = raw.trim().toUpperCase().replace(/\s+/g, "");
  if (!clean) return null;
  return clean.startsWith("SPD-") || clean.length !== 4 ? clean : `SPD-${clean}`;
}

function formatInviteCodeInput(raw: string): string {
  const clean = raw.toUpperCase().replace(/[^A-Z0-9]/g, "").slice(0, 7);
  return clean.length > 3 ? `${clean.slice(0, 3)}-${clean.slice(3)}` : clean;
}

function activeProfile(): PlayerProfile | undefined {
  return state.profiles.find((p) => p.id === state.activeProfileId);
}

function updatePref<K extends keyof UserPreferences>(key: K, val: UserPreferences[K]): void {
  state.prefs = { ...state.prefs, [key]: val };
  savePrefs(state.prefs);
  if (key === "isMuted") sound.muted = Boolean(val);
  if (key === "animationsEnabled") {
    document.body.classList.toggle("no-anim", !val);
  }
  if (state.localGame && !state.isOnlineMatch) {
    if (key === "turnTimerEnabledInSolo") state.localGame.turnTimerEnabledInSolo = Boolean(val);
    if (key === "turnTimerDurationSeconds") state.localGame.turnTimerDurationSeconds = Number(val);
    if (key === "aiDifficulty") state.localGame.aiDifficulty = val as AiDifficulty;
    if (key === "jokerMode") state.localGame.jokerMode = val as JokerMode;
    if (key === "targetWinningScore") state.localGame.targetWinningScore = Number(val);
    if (key === "cutthroatBagLimit") state.localGame.cutthroatBagLimit = Number(val);
    activeTurnKey = null;
    syncLocalTurnTimer();
  }
  render();
}

document.body.classList.toggle("no-anim", !state.prefs.animationsEnabled);

function showToast(msg: string): void {
  state.toast = msg;
  if (toastTimer != null) window.clearTimeout(toastTimer);
  toastTimer = window.setTimeout(() => {
    state.toast = null;
    render();
  }, 2400);
  render();
}

function showTalk(speaker: string, line: string): void {
  state.talkBanner = { speaker, line };
  sound.playVoiceBite(line, speaker);
  if (talkTimer != null) window.clearTimeout(talkTimer);
  talkTimer = window.setTimeout(() => {
    state.talkBanner = null;
    render();
  }, 2600);
  render();
}

function clearTimers(): void {
  if (botTimer != null) { window.clearTimeout(botTimer); botTimer = null; }
  if (turnInterval != null) { window.clearInterval(turnInterval); turnInterval = null; }
  if (shuffleTimer != null) { window.clearTimeout(shuffleTimer); shuffleTimer = null; }
  activeTurnKey = null;
  state.remainingSeconds = null;
}

// ---------- Online Networking ----------
net.onEvent = (ev) => {
  switch (ev.type) {
    case "connected":
      autoReconnectTried = false;
      state.onlineConnected = true;
      state.onlineLoading = false;
      state.onlineError = null;
      while (state.pendingOnlineActions.length > 0) {
        state.pendingOnlineActions.shift()?.();
      }
      render();
      break;
    case "room_updated":
      state.onlineRoom = ev.room;
      state.mySeat = ev.yourSeat;
      state.onlineError = null;
      state.tab = "FRIENDS";
      if (state.onlineCreds) {
        state.onlineCreds = {
          ...state.onlineCreds,
          lastRoomCode: ev.room.roomCode,
          lastReconnectToken: ev.reconnectToken
        };
        saveOnlineCreds(state.onlineCreds);
      }
      render();
      break;
    case "table_state_sync": {
      const prev = state.onlineTable;
      state.onlineTable = ev.table;
      state.mySeat = ev.table.mySeat;
      state.isOnlineMatch = true;
      state.screen = "TABLE";
      state.remainingSeconds = ev.table.remainingTurnSeconds;
      state.timerTotalSeconds = ev.table.turnTimerDurationSeconds;
      if (prev && prev.roundNumber !== ev.table.roundNumber) {
        state.hasRevealedHand = false;
        state.selectedCard = null;
        startShuffleOverlay();
      }
      if (prev && ev.table.currentTrick.plays.length === prev.currentTrick.plays.length + 1) {
        const latest = ev.table.currentTrick.plays[ev.table.currentTrick.plays.length - 1];
        sound.playCard();
        const talk = detectTableTalk(
          prev.currentTrick,
          ev.table.currentTrick,
          latest.card,
          latest.player,
          ev.table.houseRules.jokerMode,
          ev.table.gameMode === "CUTTHROAT"
        );
        if (talk) showTalk(ev.table.playerNames[talk.speaker] ?? talk.speaker, talk.line);
      }
      if (ev.table.spadesBroken && prev && !prev.spadesBroken) {
        sound.playSpadesBroken();
      }
      render();
      break;
    }
    case "action_rejected":
      if (ev.code === "ROOM_NOT_FOUND" || ev.code === "RECONNECT_FAILED") {
        if (state.onlineCreds) {
          state.onlineCreds = { ...state.onlineCreds, lastRoomCode: null, lastReconnectToken: null };
          saveOnlineCreds(state.onlineCreds);
        }
      }
      state.onlineLoading = false;
      state.onlineError = formatFriendlyError(ev.message);
      showToast(state.onlineError);
      render();
      break;
    case "toast":
      showToast(ev.message);
      break;
    case "left_room":
      state.onlineRoom = null;
      state.onlineTable = null;
      state.isOnlineMatch = false;
      state.tab = "FRIENDS";
      state.screen = "LOBBY";
      render();
      break;
    case "disconnected": {
      state.onlineConnected = false;
      state.onlineLoading = false;
      if (!ev.clean) {
        const lower = ev.reason.toLowerCase();
        const isAuthReject = lower.includes("1008") || lower.includes("401") || lower.includes("invalid bearer");
        if (isAuthReject && state.onlineCreds && !autoReconnectTried && state.pendingOnlineActions.length > 0) {
          // Render likely restarted with a fresh ephemeral HMAC secret; silently re-auth and retry once
          autoReconnectTried = true;
          void silentlyReauthAndRetry();
          return;
        }
        const friendly = formatFriendlyError(ev.reason);
        if (state.isOnlineMatch && !autoReconnectTried && state.onlineCreds?.lastRoomCode && state.onlineCreds.lastReconnectToken && !isAuthReject) {
          autoReconnectTried = true;
          reconnectOnline();
        } else if (state.isOnlineMatch) {
          showToast(friendly);
        } else {
          state.onlineError = friendly;
        }
      }
      render();
      break;
    }
  }
};

async function silentlyReauthAndRetry(): Promise<void> {
  const creds = state.onlineCreds;
  if (!creds) return;
  try {
    const resp = await net.authenticateBooth(creds.serverUrl, creds.displayName, creds.userId.replace(/^friend_/, ""));
    const updated: OnlineCredentials = {
      ...creds,
      userId: resp.userId,
      displayName: resp.displayName,
      accessToken: resp.accessToken,
      refreshToken: resp.refreshToken,
      expiresAtEpochMs: resp.expiresAtEpochMs
    };
    state.onlineCreds = updated;
    saveOnlineCreds(updated);
    state.onlineLoading = true;
    state.onlineError = null;
    net.connect(updated.serverUrl, updated.accessToken);
  } catch (err) {
    state.onlineLoading = false;
    state.onlineError = formatFriendlyError(err instanceof Error ? err.message : "Unable to reconnect.");
  }
  render();
}

// Auto-reconnect & re-acquire screen wake lock when returning from background / Safari / Messages
document.addEventListener("visibilitychange", () => {
  if (document.visibilityState === "visible") {
    void refreshWakeLock();
    if (state.isOnlineMatch && !state.onlineConnected) {
      autoReconnectTried = false;
      reconnectOnline();
    }
  } else {
    if (wakeIdleTimer != null) window.clearTimeout(wakeIdleTimer);
    wakeLockSentinel?.release().catch(() => {});
    wakeLockSentinel = null;
  }
});

async function enterFriendsBooth(): Promise<void> {
  sound.unlock();
  const name = state.onlineHandleInput.trim().slice(0, 16);
  if (name.length < 2) {
    state.onlineError = "Enter your display name (2–16 chars).";
    render();
    return;
  }
  state.onlineLoading = true;
  state.onlineError = null;
  render();
  try {
    const resp = await net.authenticateBooth(defaultServerOrigin(), name, state.onlineCreds?.userId.replace(/^friend_/, ""));
    const creds: OnlineCredentials = {
      userId: resp.userId,
      displayName: resp.displayName,
      accessToken: resp.accessToken,
      refreshToken: resp.refreshToken,
      expiresAtEpochMs: resp.expiresAtEpochMs,
      serverUrl: defaultServerOrigin(),
      lastRoomCode: state.onlineCreds?.lastRoomCode ?? null,
      lastReconnectToken: state.onlineCreds?.lastReconnectToken ?? null
    };
    state.onlineCreds = creds;
    saveOnlineCreds(creds);
    state.onlineLoading = false;
    state.tab = "FRIENDS";
    render();
  } catch (err) {
    state.onlineLoading = false;
    state.onlineError = formatFriendlyError(err instanceof Error ? err.message : "Unable to reach server.");
    render();
  }
}

function sendOrConnect(action: () => void): void {
  const creds = state.onlineCreds;
  if (!creds) {
    state.onlineError = "Enter your display name first.";
    render();
    return;
  }
  if (net.isOpen()) {
    state.onlineError = null;
    action();
    return;
  }
  state.pendingOnlineActions.push(action);
  state.onlineLoading = true;
  state.onlineError = null;
  render();
  net.connect(creds.serverUrl, creds.accessToken);
}

function createOnlineRoom(): void {
  sound.unlock();
  const rules = {
    gameMode: state.prefs.gameMode,
    jokerMode: state.prefs.jokerMode,
    cutthroatBagLimit: state.prefs.cutthroatBagLimit,
    targetWinningScore: state.prefs.targetWinningScore,
    allowNil: true,
    allowBlindNil: true,
    bagPenaltyEnabled: true,
    firstHandBoston: true
  };
  sendOrConnect(() => net.createRoom(rules, state.disconnectPolicy, state.hostPasscodeInput));
}

function joinOnlineRoom(): void {
  sound.unlock();
  const code = normalizeCode(state.joinCodeInput);
  if (!code || !/^SPD-[A-Z0-9]{4}$/.test(code)) {
    state.onlineError = "Enter an invite code like SPD-7K4Q (or last 4 characters).";
    render();
    return;
  }
  state.joinCodeInput = code;
  state.pendingInviteCode = null;
  state.tab = "FRIENDS";
  sendOrConnect(() => net.joinRoom(code, state.joinPasscodeInput));
}

function reconnectOnline(): void {
  const c = state.onlineCreds;
  if (!c?.lastRoomCode || !c.lastReconnectToken) return;
  autoReconnectTried = false;
  sendOrConnect(() => net.reconnectSession(c.lastRoomCode!, c.lastReconnectToken!));
}

function exitAndDisconnectRoom(): void {
  net.leaveAndDisconnect();
  state.pendingOnlineActions = [];
  if (!state.isOnlineMatch && state.onlineCreds) {
    state.onlineCreds = { ...state.onlineCreds, lastRoomCode: null, lastReconnectToken: null };
    saveOnlineCreds(state.onlineCreds);
  }
  state.onlineRoom = null;
  state.onlineTable = null;
  state.onlineConnected = false;
  state.onlineLoading = false;
  state.isOnlineMatch = false;
  state.onlineError = null;
  state.tab = "FRIENDS";
  state.screen = "LOBBY";
  render();
}

function exitFriendsBooth(): void {
  net.leaveAndDisconnect();
  saveOnlineCreds(null);
  state.onlineCreds = null;
  state.onlineRoom = null;
  state.onlineTable = null;
  state.onlineConnected = false;
  state.isOnlineMatch = false;
  state.onlineError = null;
  state.tab = "FRIENDS";
  state.screen = "LOBBY";
  render();
}

async function shareInvite(code: string, url: string): Promise<void> {
  const shareUrl = `${window.location.origin}/join?code=${encodeURIComponent(code)}`;
  const text = `Join my HollaHard Spades table! Code: ${code} — ${shareUrl || url}`;
  if (navigator.share) {
    try {
      await navigator.share({ title: `Spades Invite: ${code}`, text, url: shareUrl });
      return;
    } catch {
      // user canceled or unsupported
    }
  }
  try {
    await navigator.clipboard.writeText(shareUrl);
    showToast(`Copied invite link for ${code}!`);
  } catch {
    showToast(`Code: ${code}`);
  }
}

// ---------- Local Match Flow ----------
function startShuffleOverlay(): void {
  if (!state.prefs.animationsEnabled || state.prefs.gameSpeed === "INSTANT") {
    state.isShuffling = false;
    return;
  }
  state.isShuffling = true;
  sound.playShuffle();
  if (shuffleTimer != null) window.clearTimeout(shuffleTimer);
  shuffleTimer = window.setTimeout(() => {
    state.isShuffling = false;
    if (!state.isOnlineMatch) {
      syncLocalTurnTimer();
      scheduleLocalBotTurn();
    }
    render();
  }, 3700);
}

function startLocalMatch(): void {
  sound.unlock();
  let playerName = state.guestName.trim() || "Guest";
  if (state.tab === "LOCAL") {
    const p = activeProfile();
    if (!p) {
      state.authError = "Create or select a local profile first, or switch to Guest.";
      render();
      return;
    }
    playerName = p.username;
  }
  clearTimers();
  state.isOnlineMatch = false;
  state.onlineTable = null;
  state.selectedCard = null;
  state.selectedBidIdx = 0;
  state.hasRevealedHand = false;
  state.matchRecorded = false;
  state.nilAttempted = 0;
  state.nilMade = 0;
  state.localGame = createInitialLocalGame(playerName, {
    gameMode: state.prefs.gameMode,
    jokerMode: state.prefs.jokerMode,
    cutthroatBagLimit: state.prefs.cutthroatBagLimit,
    aiDifficulty: state.prefs.aiDifficulty,
    targetWinningScore: state.prefs.targetWinningScore,
    turnTimerEnabledInSolo: state.prefs.turnTimerEnabledInSolo,
    turnTimerDurationSeconds: state.prefs.turnTimerDurationSeconds
  });
  state.screen = "TABLE";
  startShuffleOverlay();
  if (!state.isShuffling) {
    syncLocalTurnTimer();
    scheduleLocalBotTurn();
  }
  render();
}

function startNextLocalRound(): void {
  if (!state.localGame) return;
  state.selectedCard = null;
  state.selectedBidIdx = 0;
  state.hasRevealedHand = false;
  state.localGame = startNewRound(state.localGame, false);
  startShuffleOverlay();
  if (!state.isShuffling) {
    syncLocalTurnTimer();
    scheduleLocalBotTurn();
  }
  render();
}

function rematchLocal(): void {
  if (!state.localGame) return;
  const name = state.localGame.playerNames.SOUTH;
  state.matchRecorded = false;
  state.nilAttempted = 0;
  state.nilMade = 0;
  state.selectedCard = null;
  state.selectedBidIdx = 0;
  state.hasRevealedHand = false;
  state.localGame = createInitialLocalGame(name, {
    gameMode: state.prefs.gameMode,
    jokerMode: state.prefs.jokerMode,
    cutthroatBagLimit: state.prefs.cutthroatBagLimit,
    aiDifficulty: state.prefs.aiDifficulty,
    targetWinningScore: state.prefs.targetWinningScore,
    turnTimerEnabledInSolo: state.prefs.turnTimerEnabledInSolo,
    turnTimerDurationSeconds: state.prefs.turnTimerDurationSeconds
  });
  startShuffleOverlay();
  if (!state.isShuffling) {
    syncLocalTurnTimer();
    scheduleLocalBotTurn();
  }
  render();
}

function recordLocalEndIfNeeded(): void {
  const gs = state.localGame;
  if (!gs || gs.phase !== "GAME_OVER" || state.matchRecorded || state.tab !== "LOCAL") return;
  const p = activeProfile();
  if (!p) return;
  const won = gs.gameMode === "CUTTHROAT" ? gs.winningPlayer === "SOUTH" : gs.winningTeam === "NORTH_SOUTH";
  recordMatchResult(p.id, gs.gameMode, won, state.nilAttempted, state.nilMade, gs.isFirstHandBoston && won);
  state.profiles = loadProfiles();
  state.matchRecorded = true;
}

function syncLocalTurnTimer(): void {
  const gs = state.localGame;
  if (!gs || state.screen !== "TABLE" || state.isShuffling || !gs.turnTimerEnabledInSolo) {
    if (turnInterval != null) { window.clearInterval(turnInterval); turnInterval = null; }
    activeTurnKey = null;
    state.remainingSeconds = null;
    return;
  }
  const waiting = (gs.phase === "BIDDING" || gs.phase === "PLAYING") && gs.currentTurn === "SOUTH" && gs.currentTrick.plays.length < 4;
  if (!waiting) {
    if (turnInterval != null) { window.clearInterval(turnInterval); turnInterval = null; }
    activeTurnKey = null;
    state.remainingSeconds = null;
    return;
  }
  const total = gs.phase === "BIDDING" ? gs.biddingTimerDurationSeconds : gs.turnTimerDurationSeconds;
  const key = `${gs.roundNumber}-${gs.phase}-${gs.currentTrick.trickNumber}-${gs.currentTrick.plays.length}-${total}`;
  if (key === activeTurnKey && turnInterval != null) return;
  if (turnInterval != null) window.clearInterval(turnInterval);
  activeTurnKey = key;
  state.remainingSeconds = total;
  state.timerTotalSeconds = total;
  turnInterval = window.setInterval(() => {
    if (state.remainingSeconds == null) return;
    state.remainingSeconds--;
    if (state.remainingSeconds <= 0) {
      window.clearInterval(turnInterval!);
      turnInterval = null;
      activeTurnKey = null;
      state.remainingSeconds = null;
      autoPlayTimeoutLocal();
    }
    render();
  }, 1000);
}

function autoPlayTimeoutLocal(): void {
  const gs = state.localGame;
  if (!gs) return;
  if (gs.phase === "BIDDING" && gs.currentTurn === "SOUTH") {
    const bid = aiDecideBid(gs.hands.SOUTH, "SOUTH", gs.bids, gs.gameMode, gs.jokerMode, gs.teamScores, gs.playerScores, gs.roundNumber);
    handleLocalBid(bid);
  } else if (gs.phase === "PLAYING" && gs.currentTurn === "SOUTH") {
    const legal = getLegalCards(gs.hands.SOUTH, gs.currentTrick, gs.spadesBroken);
    const card = aiSelectPlay(gs.hands.SOUTH, gs.currentTrick, legal, "SOUTH", gs.bids, gs.aiDifficulty, gs.jokerMode, gs.gameMode === "CUTTHROAT");
    playLocalCard(card);
  }
}

function scheduleLocalBotTurn(): void {
  if (botTimer != null) { window.clearTimeout(botTimer); botTimer = null; }
  const gs = state.localGame;
  if (!gs || state.screen !== "TABLE" || state.isShuffling) return;
  const spd = GAME_SPEED_CONFIG[state.prefs.gameSpeed];

  if (gs.phase === "PLAYING" && gs.currentTrick.plays.length === 4) {
    const win = resolveCurrentWinner(gs.currentTrick, gs.jokerMode).player;
    state.trickWinner = win;
    sound.playTrickClear();
    render();
    botTimer = window.setTimeout(() => {
      state.isSweeping = true;
      render();
      botTimer = window.setTimeout(() => {
        if (!state.localGame) return;
        state.isSweeping = false;
        state.trickWinner = null;
        state.localGame = resolveLocalTrick(state.localGame);
        recordLocalEndIfNeeded();
        syncLocalTurnTimer();
        scheduleLocalBotTurn();
        render();
      }, spd.sweepMs);
    }, spd.dwellMs);
    return;
  }

  if ((gs.phase === "BIDDING" || gs.phase === "PLAYING") && gs.currentTurn !== "SOUTH") {
    botTimer = window.setTimeout(() => {
      if (!state.localGame) return;
      const g = state.localGame;
      const seat = g.currentTurn;
      if (g.phase === "BIDDING") {
        const bid = aiDecideBid(g.hands[seat], seat, g.bids, g.gameMode, g.jokerMode, g.teamScores, g.playerScores, g.roundNumber);
        state.localGame = submitLocalBid(g, seat, bid);
      } else {
        const prevTrick = g.currentTrick;
        const legal = getLegalCards(g.hands[seat], prevTrick, g.spadesBroken);
        const card = aiSelectPlay(g.hands[seat], prevTrick, legal, seat, g.bids, g.aiDifficulty, g.jokerMode, g.gameMode === "CUTTHROAT");
        const next = applyLocalPlay(g, seat, card);
        sound.playCard();
        if (next.spadesBroken && !g.spadesBroken) sound.playSpadesBroken();
        const talk = detectTableTalk(prevTrick, next.currentTrick, card, seat, g.jokerMode, g.gameMode === "CUTTHROAT");
        if (talk) showTalk(g.playerNames[talk.speaker], talk.line);
        state.localGame = next;
      }
      syncLocalTurnTimer();
      scheduleLocalBotTurn();
      render();
    }, Math.max(80, spd.delayMs));
  }
}

function handleLocalBid(bid: WireBid): void {
  sound.unlock();
  const gs = state.localGame;
  if (!gs || gs.phase !== "BIDDING" || gs.currentTurn !== "SOUTH") return;
  if (bid.kind === "NIL" || bid.kind === "BLIND_NIL") state.nilAttempted++;
  state.hasRevealedHand = true;
  state.localGame = submitLocalBid(gs, "SOUTH", bid);
  syncLocalTurnTimer();
  scheduleLocalBotTurn();
  render();
}

function playLocalCard(card: Card): void {
  sound.unlock();
  const gs = state.localGame;
  if (!gs || gs.phase !== "PLAYING" || gs.currentTurn !== "SOUTH" || gs.currentTrick.plays.length === 4) return;
  const legal = getLegalCards(gs.hands.SOUTH, gs.currentTrick, gs.spadesBroken);
  if (!legal.some((c) => isSameCard(c, card))) {
    showToast(gs.currentTrick.plays.length === 0 && !gs.spadesBroken ? "Spades not broken yet!" : "Must follow lead suit!");
    return;
  }
  const prevTrick = gs.currentTrick;
  const next = applyLocalPlay(gs, "SOUTH", card);
  sound.playCard();
  if (next.spadesBroken && !gs.spadesBroken) sound.playSpadesBroken();
  const talk = detectTableTalk(prevTrick, next.currentTrick, card, "SOUTH", gs.jokerMode, gs.gameMode === "CUTTHROAT");
  if (talk) showTalk(gs.playerNames.SOUTH, talk.line);
  state.selectedCard = null;
  state.localGame = next;
  syncLocalTurnTimer();
  scheduleLocalBotTurn();
  render();
}

// ---------- Rendering Helpers ----------
function el<K extends keyof HTMLElementTagNameMap>(
  tag: K,
  attrs?: Record<string, string | number | boolean>,
  ...children: Array<Node | string | null | undefined | false>
): HTMLElementTagNameMap[K] {
  const node = document.createElement(tag);
  if (attrs) {
    for (const [k, v] of Object.entries(attrs)) {
      if (v === false || v == null) continue;
      if (k === "class") node.className = String(v);
      else if (k === "style") node.setAttribute("style", String(v));
      else if (k === "disabled" && v === true) node.setAttribute("disabled", "");
      else node.setAttribute(k, String(v));
    }
  }
  for (const ch of children) {
    if (ch == null || ch === false) continue;
    node.append(ch instanceof Node ? ch : document.createTextNode(ch));
  }
  return node;
}

function renderCard(card: Card, opts: { mini?: boolean; faceUp?: boolean; legal?: boolean; selected?: boolean; jokerMode?: JokerMode } = {}): HTMLElement {
  const faceUp = opts.faceUp !== false;
  const classes = ["card"];
  if (opts.mini) classes.push("mini");
  if (!faceUp) {
    classes.push("back");
    const div = el("div", { class: classes.join(" ") });
    div.append(el("img", { src: "/play/card_back.png", alt: "Card back", draggable: "false" }));
    return div;
  }
  const red = card.suit === "HEARTS" || card.suit === "DIAMONDS";
  if (red) classes.push("red");
  if (opts.legal === false) classes.push("illegal");
  if (opts.selected) classes.push("selected");
  const div = el("div", { class: classes.join(" ") });
  if (isJoker(card)) {
    const big = card.rank === "BIG_JOKER";
    div.style.color = big ? "#b71c1c" : "#0d47a1";
    div.append(
      el("div", { class: "card-corner-top" }, big ? "BJ" : "LJ", el("br"), "★"),
      el("div", { class: "card-center", style: "font-size:18px" }, "🃏"),
      el("div", { class: "card-corner-bot" }, big ? "BIG" : "LIL")
    );
  } else {
    const sym = SUIT_SYMBOL[card.suit];
    const rk = RANK_SHORT[card.rank];
    div.append(
      el("div", { class: "card-corner-top" }, rk, el("br"), sym),
      el("div", { class: "card-center" }, sym)
    );
    if (opts.jokerMode === "THREE_JOKERS_DEUCE" && isSpade(card) && card.rank === "TWO") {
      div.append(el("div", { class: "joker-badge" }, "★JKR"));
    }
    div.append(el("div", { class: "card-corner-bot" }, rk));
  }
  return div;
}

function renderTimerCircle(remaining: number | null, total: number, side: "left" | "right"): HTMLElement | null {
  if (remaining == null) return null;
  const urgent = remaining <= 5;
  const r = 14;
  const circ = 2 * Math.PI * r;
  const progress = Math.max(0, Math.min(1, remaining / Math.max(1, total)));
  const offset = circ * (1 - progress);
  const wrap = el("div", { class: `timer-circle ${urgent ? "urgent" : ""} timer-float-${side}` });
  const svg = document.createElementNS("http://www.w3.org/2000/svg", "svg");
  svg.setAttribute("viewBox", "0 0 34 34");
  const track = document.createElementNS("http://www.w3.org/2000/svg", "circle");
  track.setAttribute("cx", "17"); track.setAttribute("cy", "17"); track.setAttribute("r", String(r));
  track.setAttribute("fill", "none"); track.setAttribute("stroke", "rgba(255,255,255,0.18)"); track.setAttribute("stroke-width", "3");
  const arc = document.createElementNS("http://www.w3.org/2000/svg", "circle");
  arc.setAttribute("cx", "17"); arc.setAttribute("cy", "17"); arc.setAttribute("r", String(r));
  arc.setAttribute("fill", "none"); arc.setAttribute("stroke", urgent ? "#ff5252" : "#ffd700");
  arc.setAttribute("stroke-width", "3"); arc.setAttribute("stroke-dasharray", String(circ));
  arc.setAttribute("stroke-dashoffset", String(offset)); arc.setAttribute("stroke-linecap", "round");
  svg.append(track, arc);
  wrap.append(svg, el("span", { class: "timer-num" }, String(remaining)));
  return wrap;
}

function renderTeamBidSummary(bids: Partial<Record<PlayerPosition, WireBid>>, team: Team): string {
  const vals = teamMembers(team).map((p) => bids[p]).filter(Boolean) as WireBid[];
  if (vals.length === 0) return "Bid: —";
  const reg = vals.filter((b) => b.kind === "REGULAR").reduce((s, b) => s + b.tricks, 0);
  const nil = vals.filter((b) => b.kind === "NIL").length;
  const bnil = vals.filter((b) => b.kind === "BLIND_NIL").length;
  const parts: string[] = [];
  if (reg > 0) parts.push(String(reg));
  if (nil > 0) parts.push(nil === 1 ? "Nil" : `${nil}×Nil`);
  if (bnil > 0) parts.push(bnil === 1 ? "B.Nil" : `${bnil}×B.Nil`);
  return `Bid: ${parts.join(" + ") || "0"}${vals.length < 2 ? " + ?" : ""}`;
}

function render(): void {
  const root = document.getElementById("app");
  if (!root) return;
  root.innerHTML = "";
  if (state.screen === "WELCOME") {
    root.append(renderWelcome());
  } else if (state.screen === "LOBBY") {
    root.append(renderLobby());
  } else {
    root.append(renderTable());
  }
  if (state.showRules) root.append(renderRulesModal());
  if (state.showStats) root.append(renderStatsModal());
  if (state.showSettings) root.append(renderSettingsModal());
}

function renderWelcome(): HTMLElement {
  const wrap = el("div", { class: "splash-screen" });
  wrap.append(
    el("img", { src: "/play/welcome_splash.jpg", alt: "HollaHard Spades" }),
    el("div", { class: "splash-hint" }, "Tap anywhere to continue")
  );
  wrap.onclick = () => {
    sound.unlock();
    state.screen = "LOBBY";
    render();
  };
  window.setTimeout(() => {
    if (state.screen === "WELCOME") {
      state.screen = "LOBBY";
      render();
    }
  }, 2200);
  return wrap;
}

function renderLobby(): HTMLElement {
  const wrap = el("div", { class: "lobby-wrap" });
  const scroll = el("div", { class: "lobby-scroll" });

  // Title
  const title = el("div", { class: "lobby-title" });
  title.append(
    el("h1", {}, el("span", { class: "spade-flank" }, "♠"), "HOLLAHARD SPADES", el("span", { class: "spade-flank" }, "♠")),
    el("div", { class: "lobby-subtitle" }, "Player Profile & Match Setup")
  );
  scroll.append(title);

  // Helpful iOS Add-to-Home-Screen tip
  if (state.showIosHint) {
    const hint = el("div", { class: "ios-hint" });
    hint.append(el("span", {}, "📲 iPhone tip: tap Share → Add to Home Screen for full-screen play."));
    const close = el("button", { class: "btn btn-sm btn-outline", style: "padding:2px 6px;" }, "✕");
    close.onclick = () => { state.showIosHint = false; render(); };
    hint.append(close);
    scroll.append(hint);
  }

  // Tabs
  const tabs = el("div", { class: "tabs" });
  const addTab = (id: LobbyTab, label: string, beta = false) => {
    const b = el("button", { class: `tab-btn ${state.tab === id ? "active" : ""}` }, label, beta ? el("span", { class: "beta-tag" }, "BETA") : null);
    b.onclick = () => {
      sound.unlock();
      state.tab = id;
      state.authError = null;
      state.onlineError = null;
      render();
    };
    tabs.append(b);
  };
  addTab("LOCAL", "🔒 Local");
  addTab("FRIENDS", "👥 Friends", true);
  addTab("GUEST", "🎲 Guest");
  scroll.append(tabs);

  // Tab content card
  const tabCard = el("div", { class: "card-panel" });
  if (state.tab === "LOCAL") {
    const cur = activeProfile();
    if (cur) {
      const top = el("div", { style: "display:flex;justify-content:space-between;align-items:center;margin-bottom:8px;" });
      const info = el("div");
      const wl = `${cur.stats.wins}W–${cur.stats.losses}L`;
      info.append(
        el("div", { style: "font-weight:900;color:#ffd700;font-size:13.5px;" }, cur.username),
        el("div", { style: "font-size:10.5px;color:#b8c9c2;" }, `Local Profile • ${wl}`)
      );
      const statsBtn = el("button", { class: "btn btn-sm btn-outline" }, "Stats");
      statsBtn.onclick = () => { state.showStats = true; render(); };
      top.append(info, statsBtn);
      tabCard.append(top);
    }
    tabCard.append(el("div", { class: "panel-title" }, "+ CREATE LOCAL PROFILE"));
    const input = el("input", { class: "text-input", placeholder: "Username (2–16 chars)", value: state.newProfileName, maxlength: 16, style: "margin-top:6px;" }) as HTMLInputElement;
    input.oninput = () => { state.newProfileName = input.value; };
    const createBtn = el("button", { class: "btn btn-gold btn-block", style: "margin-top:8px;" }, "Create Profile & Sign In");
    createBtn.onclick = () => {
      const res = createProfile(state.newProfileName);
      if (typeof res === "string") state.authError = res;
      else {
        state.profiles = loadProfiles();
        state.activeProfileId = res.id;
        state.newProfileName = "";
        state.authError = null;
      }
      render();
    };
    tabCard.append(input, createBtn);
    if (state.authError) tabCard.append(el("div", { class: "error-banner", style: "margin-top:8px;" }, state.authError));

    if (state.profiles.length > 0) {
      tabCard.append(el("div", { class: "section-label" }, "SAVED PROFILES"));
      for (const p of state.profiles) {
        const row = el("div", { class: `profile-item ${p.id === state.activeProfileId ? "active" : ""}` });
        const left = el("div", { style: "cursor:pointer;flex:1;" },
          el("div", { style: "font-weight:800;font-size:12.5px;" }, p.username),
          el("div", { style: "font-size:10px;color:#b8c9c2;" }, `${p.stats.wins}W–${p.stats.losses}L`)
        );
        left.onclick = () => {
          state.activeProfileId = p.id;
          setActiveProfileId(p.id);
          render();
        };
        const del = el("button", { class: "btn btn-sm btn-danger" }, "Delete");
        del.onclick = () => {
          if (confirm(`Delete profile "${p.username}" and all its stats?`)) {
            deleteProfile(p.id);
            state.profiles = loadProfiles();
            state.activeProfileId = getActiveProfileId();
            render();
          }
        };
        row.append(left, del);
        tabCard.append(row);
      }
    }
  } else if (state.tab === "FRIENDS") {
    tabCard.append(
      el("div", { class: "beta-banner" },
        el("span", { class: "beta-tag" }, "BETA"),
        el("span", {}, "Multiplayer mode is in Beta — expect occasional reconnects or brief server wake-up delays.")
      )
    );
    if (state.onlineError) {
      tabCard.append(el("div", { class: "error-banner" }, state.onlineError));
    }

    if (!state.onlineCreds) {
      tabCard.append(
        el("div", { class: "panel-title" }, "FRIENDS-ONLY PRIVATE BOOTH"),
        el("div", { class: "panel-sub", style: "margin-bottom:8px;" }, "No Google/Facebook login required • Invite-only rooms • Zero opponent card leaks")
      );
      const handleInput = el("input", { class: "text-input", placeholder: "Your Display Name (2–16 chars)", value: state.onlineHandleInput, maxlength: 16 }) as HTMLInputElement;
      handleInput.oninput = () => { state.onlineHandleInput = handleInput.value; };
      const enterBtn = el("button", { class: "btn btn-gold btn-block", style: "margin-top:8px;", disabled: state.onlineLoading },
        state.onlineLoading ? "Connecting..." : "🤝 ENTER FRIENDS BOOTH"
      );
      enterBtn.onclick = () => { void enterFriendsBooth(); };
      tabCard.append(handleInput, enterBtn);
    } else if (!state.onlineRoom) {
      const top = el("div", { style: "display:flex;justify-content:space-between;align-items:center;gap:8px;" });
      top.append(
        el("div", {},
          el("div", { style: "font-weight:900;color:#ffd700;font-size:13px;" }, `🤝 ${state.onlineCreds.displayName}`),
          el("div", { style: "font-size:10px;color:#80cbc4;" }, state.onlineConnected ? "● Connected" : "○ Invite-Only Lobby")
        )
      );
      const exitBooth = el("button", { class: "btn btn-sm btn-danger" }, "Exit & Disconnect");
      exitBooth.onclick = exitFriendsBooth;
      top.append(exitBooth);
      tabCard.append(top);

      if (state.onlineCreds.lastRoomCode) {
        const recon = el("button", { class: "btn btn-outline btn-block", style: "margin-top:8px;" }, `↻ Reconnect Table ${state.onlineCreds.lastRoomCode}`);
        recon.onclick = reconnectOnline;
        tabCard.append(recon);
      }

      tabCard.append(el("div", { class: "section-label" }, "JOIN WITH INVITE CODE"));
      const codeRow = el("div", { style: "display:flex;gap:6px;" });
      const codeIn = el("input", { class: "text-input", placeholder: "SPD-7K4Q", value: state.joinCodeInput, maxlength: 8, style: "flex:1.4;text-transform:uppercase;" }) as HTMLInputElement;
      codeIn.oninput = () => {
        const formatted = formatInviteCodeInput(codeIn.value);
        state.joinCodeInput = formatted;
        if (codeIn.value !== formatted) codeIn.value = formatted;
      };
      const passIn = el("input", { class: "text-input", placeholder: "PIN (opt)", value: state.joinPasscodeInput, maxlength: 8, style: "flex:1;" }) as HTMLInputElement;
      passIn.oninput = () => { state.joinPasscodeInput = passIn.value; };
      codeRow.append(codeIn, passIn);
      const joinBtn = el("button", { class: "btn btn-gold btn-block", style: "margin-top:6px;", disabled: state.onlineLoading }, "Join Table");
      joinBtn.onclick = joinOnlineRoom;
      tabCard.append(codeRow, joinBtn);

      tabCard.append(el("div", { class: "section-label" }, "HOST A NEW PRIVATE TABLE"));
      const hostPass = el("input", { class: "text-input", placeholder: "Optional 4-digit passcode", value: state.hostPasscodeInput, maxlength: 8 }) as HTMLInputElement;
      hostPass.oninput = () => { state.hostPasscodeInput = hostPass.value; };
      const polRow = el("div", { class: "pill-row", style: "margin-top:6px;" });
      ([["AUTO_BOT_30S", "Bot 30s"], ["AUTO_BOT_60S", "Bot 60s"], ["PAUSE_FOR_RECONNECT", "Pause"]] as Array<[DisconnectPolicy, string]>).forEach(([pol, lbl]) => {
        const b = el("button", { class: `pill ${state.disconnectPolicy === pol ? "selected" : ""}` }, lbl);
        b.onclick = () => { state.disconnectPolicy = pol; render(); };
        polRow.append(b);
      });
      const hostBtn = el("button", { class: "btn btn-blue btn-block", style: "margin-top:6px;", disabled: state.onlineLoading }, "Create Invite Room");
      hostBtn.onclick = createOnlineRoom;
      tabCard.append(hostPass, polRow, hostBtn);
    } else {
      const room = state.onlineRoom;
      const isHost = room.hostSeat === state.mySeat;
      const head = el("div", { style: "display:flex;justify-content:space-between;align-items:center;margin-bottom:6px;gap:8px;" });
      head.append(
        el("div", {},
          el("div", { style: "font-weight:900;color:#ffd700;font-size:15px;" }, `TABLE ${room.roomCode}`),
          el("div", { style: "font-size:10px;color:#cbd7d2;" }, `${GAME_MODE_META[room.houseRules.gameMode].label} • /${room.houseRules.targetWinningScore} pts`)
        )
      );
      const shareBtn = el("button", { class: "btn btn-sm btn-blue" }, "📤 Share Invite");
      shareBtn.onclick = () => { void shareInvite(room.roomCode, room.inviteUrl); };
      head.append(shareBtn);
      tabCard.append(head);

      for (const s of room.seats) {
        const row = el("div", { class: `seat-row ${s.seat === state.mySeat ? "mine" : ""}` });
        const seatLabel = `${s.seat}${room.hostSeat === s.seat ? " ★" : ""}`;
        row.append(
          el("div", {},
            el("div", { style: "font-size:10px;color:#b8c9c2;" }, seatLabel),
            el("div", { style: "font-weight:800;font-size:12.5px;" }, s.displayName)
          )
        );
        const actions = el("div", { style: "display:flex;gap:4px;" });
        if (!s.isHuman && s.seat !== state.mySeat) {
          const sit = el("button", { class: "btn btn-sm btn-outline" }, "Sit");
          sit.onclick = () => net.claimSeat(s.seat);
          actions.append(sit);
          if (isHost && !room.matchStarted) {
            const nextMode = s.seatMode === "BOT_FILL" ? "RESERVED_OPEN" : "BOT_FILL";
            const modeBtn = el("button", { class: "btn btn-sm btn-outline" }, s.seatMode === "BOT_FILL" ? "Bot" : "Open");
            modeBtn.onclick = () => net.setSeatMode(s.seat, nextMode);
            actions.append(modeBtn);
          }
        }
        row.append(actions);
        tabCard.append(row);
      }

      const foot = el("div", { style: "display:flex;gap:8px;margin-top:10px;" });
      const exitBtn = el("button", { class: "btn btn-danger", style: "flex:1;" }, "Exit & Disconnect");
      exitBtn.onclick = exitAndDisconnectRoom;
      foot.append(exitBtn);
      if (isHost) {
        const dealBtn = el("button", { class: "btn btn-gold", style: "flex:1.4;" }, "▶ READY & DEAL");
        dealBtn.onclick = () => net.startMatch();
        foot.append(dealBtn);
      }
      tabCard.append(foot);
    }
  } else {
    tabCard.append(el("div", { class: "panel-title" }, "ENTER YOUR GUEST NAME"));
    const gIn = el("input", { class: "text-input", value: state.guestName, maxlength: 16, style: "margin-top:6px;" }) as HTMLInputElement;
    gIn.oninput = () => { state.guestName = gIn.value; };
    tabCard.append(gIn, el("div", { class: "panel-sub", style: "margin-top:8px;" }, "3 smart bots will join the table. Guest games do not save win/loss stats."));
  }
  scroll.append(tabCard);

  // Game Mode collapsible card (collapsed by default)
  const gmCard = el("div", { class: "card-panel" });
  const gmHead = el("div", { class: "panel-header" });
  gmHead.append(
    el("div", {},
      el("div", { class: "panel-title" }, `GAME MODE: ${GAME_MODE_META[state.prefs.gameMode].label.toUpperCase()}`),
      el("div", { class: "panel-sub" }, `${JOKER_MODE_META[state.prefs.jokerMode].label} • ${state.prefs.aiDifficulty} • ${state.prefs.targetWinningScore} pts • ${TABLE_THEME_META[state.prefs.tableTheme].label}`)
    )
  );
  const gmRight = el("div", { style: "display:flex;align-items:center;gap:8px;" });
  const rulesBtn = el("button", { class: "btn btn-sm btn-outline", style: "padding:3px 7px;font-size:10px;" }, "📖 Rules");
  rulesBtn.onclick = (e) => { e.stopPropagation(); state.showRules = true; render(); };
  gmRight.append(rulesBtn, el("span", { style: "color:#ffd700;font-weight:900;" }, state.gameModeExpanded ? "▲" : "▼"));
  gmHead.append(gmRight);
  gmHead.onclick = () => { state.gameModeExpanded = !state.gameModeExpanded; render(); };
  gmCard.append(gmHead);

  if (state.gameModeExpanded) {
    const modeRow = el("div", { class: "pill-row", style: "margin-top:8px;" });
    (["STANDARD", "MIRROR", "SUICIDE", "WHIZ", "CUTTHROAT"] as GameMode[]).forEach((m) => {
      const b = el("button", { class: `pill ${state.prefs.gameMode === m ? "selected" : ""}` }, GAME_MODE_META[m].label);
      b.onclick = () => updatePref("gameMode", m);
      modeRow.append(b);
    });
    gmCard.append(modeRow);

    gmCard.append(el("div", { class: "section-label" }, "JOKER DECK"));
    const jRow = el("div", { class: "pill-row" });
    (["NONE", "TWO_JOKERS", "THREE_JOKERS_DEUCE"] as JokerMode[]).forEach((jm) => {
      const b = el("button", { class: `pill ${state.prefs.jokerMode === jm ? "selected" : ""}` }, JOKER_MODE_META[jm].label);
      b.onclick = () => updatePref("jokerMode", jm);
      jRow.append(b);
    });
    gmCard.append(jRow, el("div", { class: "panel-sub" }, JOKER_MODE_META[state.prefs.jokerMode].desc));

    if (state.prefs.gameMode === "CUTTHROAT") {
      gmCard.append(el("div", { class: "section-label" }, "CUTTHROAT BAG LIMIT"));
      const bRow = el("div", { class: "pill-row" });
      [10, 5].forEach((lim) => {
        const b = el("button", { class: `pill ${state.prefs.cutthroatBagLimit === lim ? "selected" : ""}` }, `${lim} Bags`);
        b.onclick = () => updatePref("cutthroatBagLimit", lim);
        bRow.append(b);
      });
      gmCard.append(bRow);
    }

    gmCard.append(el("div", { class: "section-label" }, "AI DIFFICULTY"));
    const dRow = el("div", { class: "pill-row" });
    (["EASY", "MEDIUM", "HARD"] as AiDifficulty[]).forEach((d) => {
      const b = el("button", { class: `pill ${state.prefs.aiDifficulty === d ? "selected" : ""}` }, d[0] + d.slice(1).toLowerCase());
      b.onclick = () => updatePref("aiDifficulty", d);
      dRow.append(b);
    });
    gmCard.append(dRow);

    gmCard.append(el("div", { class: "section-label" }, "WINNING SCORE"));
    const sRow = el("div", { class: "pill-row" });
    [200, 300, 500].forEach((sc) => {
      const b = el("button", { class: `pill ${state.prefs.targetWinningScore === sc ? "selected" : ""}` }, `${sc} pts`);
      b.onclick = () => updatePref("targetWinningScore", sc);
      sRow.append(b);
    });
    gmCard.append(sRow);

    gmCard.append(el("div", { class: "section-label" }, "TABLE THEME"));
    const tRow = el("div", { class: "pill-row" });
    (["CLASSIC_WOOD", "CASINO_ROYAL", "STEEL_LOUNGE"] as TableTheme[]).forEach((th) => {
      const b = el("button", { class: `pill ${state.prefs.tableTheme === th ? "selected" : ""}` }, TABLE_THEME_META[th].label);
      b.onclick = () => updatePref("tableTheme", th);
      tRow.append(b);
    });
    gmCard.append(tRow, el("div", { class: "panel-sub" }, TABLE_THEME_META[state.prefs.tableTheme].desc));
  }
  scroll.append(gmCard);

  // Options collapsible card (collapsed by default)
  const opCard = el("div", { class: "card-panel" });
  const opHead = el("div", { class: "panel-header" });
  const sStr = state.prefs.isMuted ? "Sound OFF" : "Sound ON";
  const aStr = state.prefs.animationsEnabled ? "Animations ON" : "Animations OFF";
  const tStr = state.prefs.turnTimerEnabledInSolo ? `Timer ${state.prefs.turnTimerDurationSeconds}s` : "Timer OFF";
  opHead.append(
    el("div", {},
      el("div", { class: "panel-title" }, "OPTIONS"),
      el("div", { class: "panel-sub" }, `${sStr} • ${aStr} • ${tStr}`)
    ),
    el("span", { style: "color:#ffd700;font-weight:900;" }, state.optionsExpanded ? "▲" : "▼")
  );
  opHead.onclick = () => { state.optionsExpanded = !state.optionsExpanded; render(); };
  opCard.append(opHead);

  if (state.optionsExpanded) {
    const sndRow = el("div", { class: "toggle-row" });
    sndRow.append(
      el("div", { class: "toggle-title" }, "SOUND EFFECTS"),
      el("div", { class: state.prefs.isMuted ? "status-off" : "status-on" }, state.prefs.isMuted ? "🔇 MUTED" : "🔊 ON")
    );
    sndRow.onclick = () => updatePref("isMuted", !state.prefs.isMuted);
    opCard.append(sndRow);

    const animRow = el("div", { class: "toggle-row" });
    animRow.append(
      el("div", {}, el("div", { class: "toggle-title" }, "ANIMATIONS"), el("div", { class: "toggle-sub" }, "Shuffle & glowing turn highlights")),
      el("div", { class: state.prefs.animationsEnabled ? "status-on" : "status-off" }, state.prefs.animationsEnabled ? "✨ ON" : "OFF")
    );
    animRow.onclick = () => updatePref("animationsEnabled", !state.prefs.animationsEnabled);
    opCard.append(animRow);

    const tmrRow = el("div", { class: "toggle-row" });
    tmrRow.append(
      el("div", {}, el("div", { class: "toggle-title" }, "TURN TIMER"), el("div", { class: "toggle-sub" }, `Solo optional (33s bid / ${state.prefs.turnTimerDurationSeconds}s play)`)),
      el("div", { class: state.prefs.turnTimerEnabledInSolo ? "status-auto" : "status-off" }, state.prefs.turnTimerEnabledInSolo ? "⏱ ON" : "OFF")
    );
    tmrRow.onclick = () => updatePref("turnTimerEnabledInSolo", !state.prefs.turnTimerEnabledInSolo);
    opCard.append(tmrRow);

    if (state.prefs.turnTimerEnabledInSolo) {
      const durRow = el("div", { class: "pill-row", style: "margin-top:6px;" });
      [10, 15, 18, 20, 30].forEach((sec) => {
        const b = el("button", { class: `pill ${state.prefs.turnTimerDurationSeconds === sec ? "selected" : ""}` }, `${sec}s`);
        b.onclick = () => updatePref("turnTimerDurationSeconds", sec);
        durRow.append(b);
      });
      opCard.append(durRow);
    }

    const privWrap = el("div", { style: "text-align:center;margin-top:8px;" });
    privWrap.append(el("a", { href: "/privacy", target: "_blank", style: "color:#80cbc4;font-size:10.5px;" }, "Privacy Policy"));
    opCard.append(privWrap);
  }
  scroll.append(opCard);
  wrap.append(scroll);

  // Bottom-pinned primary CTA
  const footer = el("div", { class: "lobby-footer" });
  const ctaLabel =
    state.tab === "GUEST"
      ? `DEAL CARDS AS ${state.guestName.trim().toUpperCase() || "GUEST"}`
      : state.tab === "LOCAL" && activeProfile()
      ? `DEAL CARDS AS ${activeProfile()!.username.toUpperCase()}`
      : state.tab === "FRIENDS"
      ? "PLAY SOLO QUICK MATCH"
      : "SELECT A PROFILE TO PLAY";
  const cta = el("button", { class: "cta-btn" }, ctaLabel);
  cta.onclick = () => {
    if (state.tab === "FRIENDS") {
      state.tab = "GUEST";
    }
    startLocalMatch();
  };
  footer.append(cta);
  wrap.append(footer);
  return wrap;
}

function renderTable(): HTMLElement {
  const isOnline = state.isOnlineMatch && state.onlineTable !== null;
  const ot = state.onlineTable;
  const lg = state.localGame;
  if (!ot && !lg) return el("div");

  const viewerSeat: PlayerPosition = isOnline ? ot!.mySeat : "SOUTH";
  const leftSeat = NEXT_SEAT[viewerSeat];
  const topSeat = PARTNER_SEAT[viewerSeat];
  const rightSeat = PREV_SEAT[viewerSeat];
  const myTeam = seatTeam(viewerSeat);
  const oTeam = oppTeam(myTeam);

  const gameMode = isOnline ? ot!.gameMode : lg!.gameMode;
  const jokerMode = isOnline ? ot!.houseRules.jokerMode : lg!.jokerMode;
  const targetScore = isOnline ? ot!.targetWinningScore : lg!.targetWinningScore;
  const roundNumber = isOnline ? ot!.roundNumber : lg!.roundNumber;
  const phase = isOnline ? ot!.phase : lg!.phase;
  const dealer = isOnline ? ot!.dealer : lg!.dealer;
  const currentTurn = isOnline ? ot!.currentTurn : lg!.currentTurn;
  const bids = isOnline ? ot!.bids : lg!.bids;
  const trick = isOnline ? ot!.currentTrick : lg!.currentTrick;
  const tricksWon = isOnline ? ot!.tricksWon : lg!.tricksWon;
  const spadesBroken = isOnline ? ot!.spadesBroken : lg!.spadesBroken;
  const teamScores = isOnline ? ot!.teamScores : lg!.teamScores;
  const cumBags = isOnline ? ot!.cumulativeBags : lg!.cumulativeBags;
  const playerScores = isOnline ? ot!.playerScores : lg!.playerScores;
  const playerBags = isOnline ? ot!.playerBags : lg!.playerBags;
  const playerNames = isOnline ? ot!.playerNames : lg!.playerNames;
  const myHand = isOnline ? ot!.myHand : lg!.hands.SOUTH;
  const isCutthroat = gameMode === "CUTTHROAT";
  const cardCountFor = (pos: PlayerPosition) => (isOnline ? ot!.seatCardCounts[pos] ?? 0 : lg!.hands[pos]?.length ?? 0);

  const blindNilEligible =
    phase === "BIDDING" &&
    currentTurn === viewerSeat &&
    !state.hasRevealedHand &&
    isBlindNilAllowed(gameMode, roundNumber, viewerSeat, teamScores, playerScores);
  const cardsFaceUp = !blindNilEligible;

  const root = el("div", { class: `table-root theme-${state.prefs.tableTheme}` });

  // Scoreboard Header
  const header = el("div", { class: "table-header" });
  const nsCol = el("div", { class: "team-col" });
  const ewCol = el("div", { class: "team-col right" });
  if (isCutthroat) {
    nsCol.append(
      el("div", { class: "team-label" }, "YOU (SOLO)"),
      el("div", { class: "team-pts" }, `${playerScores[viewerSeat] ?? 0} pts`),
      el("div", { class: "team-bid" }, `Bid: ${formatBid(bids[viewerSeat])}`),
      el("div", { class: "team-bags" }, `Bags: ${playerBags[viewerSeat] ?? 0}`)
    );
    const sorted = [...ALL_SEATS].sort((a, b) => (playerScores[b] ?? 0) - (playerScores[a] ?? 0));
    const lead = sorted.find((s) => s !== viewerSeat) ?? sorted[0];
    ewCol.append(
      el("div", { class: "team-label" }, playerNames[lead] ?? lead),
      el("div", { class: "team-pts" }, `${playerScores[lead] ?? 0} pts`),
      el("div", { class: "team-bid" }, `Bid: ${formatBid(bids[lead])}`),
      el("div", { class: "team-bags" }, `Bags: ${playerBags[lead] ?? 0}`)
    );
  } else {
    const mkDots = (count: number) => {
      const d = el("div", { class: "bag-dots" });
      for (let i = 0; i < 10; i++) {
        d.append(el("span", { class: `bag-dot ${i < count ? (count >= 7 ? "danger" : "filled") : ""}` }));
      }
      return d;
    };
    nsCol.append(
      el("div", { class: "team-label" }, "US"),
      el("div", { class: "team-pts" }, `${teamScores[myTeam] ?? 0} pts`),
      el("div", { class: "team-bid" }, renderTeamBidSummary(bids, myTeam)),
      el("div", { class: "team-bags" }, `Bags: ${cumBags[myTeam] ?? 0}/10`),
      mkDots(cumBags[myTeam] ?? 0)
    );
    ewCol.append(
      el("div", { class: "team-label" }, "THEM"),
      el("div", { class: "team-pts" }, `${teamScores[oTeam] ?? 0} pts`),
      el("div", { class: "team-bid" }, renderTeamBidSummary(bids, oTeam)),
      el("div", { class: "team-bags" }, `Bags: ${cumBags[oTeam] ?? 0}/10`),
      mkDots(cumBags[oTeam] ?? 0)
    );
  }

  const center = el("div", { class: "header-center" });
  const jTag = jokerMode === "NONE" ? "" : jokerMode === "TWO_JOKERS" ? " • 2J" : " • 3J";
  const mChip = el("span", { class: "mode-chip" }, `${GAME_MODE_META[gameMode].label.toUpperCase()}${jTag}`);
  mChip.onclick = () => { state.showSettings = true; render(); };
  center.append(
    el("div", { class: "header-mode-line" }, el("span", { style: "color:#ffd700;font-weight:900;" }, "SPADES"), mChip, el("span", { style: "color:#cfd8dc;" }, `R${roundNumber} • /${targetScore}`))
  );
  const ctrls = el("div", { class: "header-controls" });
  const spdBtn = el("button", { class: "ctrl-btn" }, GAME_SPEED_CONFIG[state.prefs.gameSpeed].label);
  spdBtn.onclick = () => {
    const order: GameSpeed[] = ["VERY_SLOW", "SLOW", "NORMAL", "INSTANT"];
    const next = order[(order.indexOf(state.prefs.gameSpeed) + 1) % order.length];
    updatePref("gameSpeed", next);
  };
  const muteBtn = el("button", { class: "ctrl-btn" }, state.prefs.isMuted ? "🔇" : "🔊");
  muteBtn.onclick = () => updatePref("isMuted", !state.prefs.isMuted);
  const setBtn = el("button", { class: "ctrl-btn" }, "⚙️");
  setBtn.onclick = () => { state.showSettings = true; render(); };
  ctrls.append(spdBtn, muteBtn, setBtn);
  center.append(ctrls);
  header.append(nsCol, center, ewCol);
  root.append(header);

  const felt = el("div", { class: "felt-surface" });

  // Own-connection lost banner with one-tap Reconnect button
  if (isOnline && !state.onlineConnected) {
    const rb = el("div", { class: "pause-banner", style: "background:rgba(142,31,31,0.95);" });
    rb.append(el("span", {}, state.onlineLoading ? "↻ Reconnecting to table..." : "⚠ Connection lost — tap to rejoin"));
    const btn = el("button", { class: "btn btn-sm btn-gold", disabled: state.onlineLoading }, state.onlineLoading ? "..." : "↻ Reconnect");
    btn.onclick = reconnectOnline;
    rb.append(btn);
    felt.append(rb);
  }

  // Disconnect pause banner (online only)
  if (isOnline && ot!.pausedForSeat) {
    const pb = el("div", { class: "pause-banner" });
    const cd = ot!.botTakeoverCountdownSeconds != null ? ` (${ot!.botTakeoverCountdownSeconds}s)` : "";
    pb.append(el("span", {}, `⏸ ${ot!.pausedReason ?? "Player disconnected"}${cd}`));
    if (state.onlineRoom && state.onlineRoom.hostSeat === viewerSeat) {
      const takeover = el("button", { class: "btn btn-sm btn-gold" }, "Bot Takeover");
      takeover.onclick = () => net.forceBotTakeover(ot!.pausedForSeat!);
      pb.append(takeover);
    }
    felt.append(pb);
  }

  // Helper for player badge + rotating circle timer
  const mkBadge = (pos: PlayerPosition, timerSide: "left" | "right") => {
    const wrap = el("div", { class: "seat-wrapper" });
    const isTurn = currentTurn === pos;
    const isMine = !isCutthroat && seatTeam(pos) === myTeam;
    const badge = el("div", { class: `badge ${isMine ? "team-mine" : ""} ${isTurn ? "turn-active" : ""}` });
    const dDot = dealer === pos ? el("span", { class: "dealer-dot", title: "Dealer" }, "D") : null;
    badge.append(
      el("div", { class: "badge-name" }, playerNames[pos] ?? pos, dDot),
      el("div", { class: "badge-bid" }, `Bid: ${formatBid(bids[pos])}`),
      el("div", { class: "badge-won" }, `Won: ${tricksWon[pos] ?? 0}`)
    );
    if (pos !== viewerSeat) {
      badge.append(el("div", { class: "badge-cards" }, `🂠 ${cardCountFor(pos)}`));
    }
    wrap.append(badge);
    if (isTurn && state.remainingSeconds != null) {
      const t = renderTimerCircle(state.remainingSeconds, state.timerTotalSeconds, timerSide);
      if (t) wrap.append(t);
    }
    return wrap;
  };

  // Top Seat (North — timer LEFT)
  const topArea = el("div", { class: "top-seat-area" });
  topArea.append(mkBadge(topSeat, "left"));
  felt.append(topArea);

  // Middle Area (West timer RIGHT, Trick Center, East timer LEFT)
  const mid = el("div", { class: "middle-area" });
  mid.append(mkBadge(leftSeat, "right"));

  const trickWrap = el("div", { class: "trick-wrap" });
  if (state.trickWinner) {
    trickWrap.append(el("div", { class: "book-winner-banner" }, `${playerNames[state.trickWinner] ?? state.trickWinner} wins the book!`));
  }
  const leadSym = trick.plays.length > 0 ? ` • Lead: ${SUIT_SYMBOL[trick.plays[0].card.suit]}` : "";
  const brokenSym = spadesBroken ? " • ♠ Broken" : "";
  trickWrap.append(el("div", { class: "book-pill" }, `Book #${trick.trickNumber}${leadSym}${brokenSym}`));

  const circle = el("div", { class: `trick-circle ${state.isSweeping ? "sweeping" : ""}` });
  for (const p of trick.plays) {
    // Map absolute seat to visual slot relative to viewerSeat
    const visual = p.player === viewerSeat ? "SOUTH" : p.player === leftSeat ? "WEST" : p.player === topSeat ? "NORTH" : "EAST";
    const slot = el("div", { class: `trick-slot ${visual}` });
    slot.append(renderCard(p.card, { mini: true, jokerMode }));
    circle.append(slot);
  }
  trickWrap.append(circle);
  mid.append(trickWrap);
  mid.append(mkBadge(rightSeat, "left"));

  if (state.talkBanner) {
    mid.append(el("div", { class: "talk-banner" }, `💬 ${state.talkBanner.speaker}: "${state.talkBanner.line}"`));
  }
  if (state.toast) {
    mid.append(el("div", { class: "toast-banner" }, state.toast));
  }
  if (state.isShuffling) {
    const ov = el("div", { class: "shuffle-overlay" });
    const stage = el("div", { class: "shuffle-stage" });
    for (let i = -3; i <= 3; i++) {
      const c = el("div", { class: "shuffle-card", style: `--i:${i};--side:${i < 0 ? -1 : 1};animation-delay:${Math.abs(i) * 0.05}s;` });
      c.append(el("img", { src: "/play/card_back.png", alt: "" }));
      stage.append(c);
    }
    ov.append(stage, el("div", { class: "shuffle-pill" }, "SHUFFLING...", el("div", { class: "shuffle-bar" }, el("div"))));
    mid.append(ov);
  }
  felt.append(mid);

  // South Area (TRAM, Badge + timer LEFT, Bidding bar, Hand fan)
  const south = el("div", { class: "south-area" });
  if (!isOnline && lg && phase === "PLAYING" && hasTram(lg, "NORTH_SOUTH")) {
    const tBtn = el("button", { class: "tram-btn" }, "🏆 TRAM — The Rest Are Mine!");
    tBtn.onclick = () => {
      if (!state.localGame) return;
      state.localGame = claimLocalTram(state.localGame, "NORTH_SOUTH");
      recordLocalEndIfNeeded();
      clearTimers();
      render();
    };
    south.append(tBtn);
  } else if (isOnline && ot!.isTramAdvisory) {
    south.append(el("div", { class: "tram-advisory" }, "👀 You hold the rest — play carefully!"));
  }

  south.append(mkBadge(viewerSeat, "left"));

  // Bidding controls
  if (phase === "BIDDING" && currentTurn === viewerSeat && !state.isShuffling) {
    const legalBids = getLegalBids(myHand, viewerSeat, bids, gameMode, teamScores, playerScores, roundNumber);
    const bar = el("div", { class: "bidding-bar" });
    if (blindNilEligible && !state.hasRevealedHand) {
      const prompt = el("div", { style: "display:flex;gap:8px;justify-content:center;" });
      const bNilBtn = el("button", { class: "btn btn-gold", style: "flex:1;" }, "🕶 BLIND NIL (±200)");
      bNilBtn.onclick = () => {
        if (isOnline) net.submitBid(ot!.stateSeq, { kind: "BLIND_NIL", tricks: 0 });
        else handleLocalBid({ kind: "BLIND_NIL", tricks: 0 });
      };
      const revealBtn = el("button", { class: "btn btn-outline", style: "flex:1;" }, "👁 Reveal Cards");
      revealBtn.onclick = () => { state.hasRevealedHand = true; sound.playSlide(); render(); };
      prompt.append(bNilBtn, revealBtn);
      bar.append(prompt);
    } else {
      const grid = el("div", { class: "bid-grid" });
      if (state.selectedBidIdx >= legalBids.length) state.selectedBidIdx = 0;
      legalBids.forEach((b, idx) => {
        const pill = el("button", {
          class: `bid-pill ${b.kind !== "REGULAR" ? "nil" : ""} ${idx === state.selectedBidIdx ? "selected" : ""}`
        }, formatBid(b));
        pill.onclick = () => { state.selectedBidIdx = idx; render(); };
        grid.append(pill);
      });
      const confirm = el("button", { class: "btn btn-gold btn-block", style: "margin-top:4px;padding:7px;" }, `Place Bid: ${formatBid(legalBids[state.selectedBidIdx])}`);
      confirm.onclick = () => {
        const chosen = legalBids[state.selectedBidIdx];
        if (isOnline) net.submitBid(ot!.stateSeq, chosen);
        else handleLocalBid(chosen);
      };
      bar.append(grid, confirm);
    }
    south.append(bar);
  }

  // Hand Fan with free 2D touch/mouse drag-to-play!
  const sortedHand = sortHandAlternating(myHand, jokerMode);
  const legalCards = phase === "PLAYING" && currentTurn === viewerSeat && trick.plays.length < 4
    ? getLegalCards(myHand, trick, spadesBroken)
    : [];
  const fan = el("div", { class: "hand-fan" });
  const cardW = 56;
  const availW = Math.min(window.innerWidth, 540) - 24;
  const n = sortedHand.length;
  const step = n <= 1 ? cardW : Math.min(cardW, (availW - cardW) / (n - 1));
  const totalW = n <= 1 ? cardW : step * (n - 1) + cardW;
  const startX = Math.max(4, (availW - totalW) / 2);

  sortedHand.forEach((card, idx) => {
    const isLegal = cardsFaceUp && phase === "PLAYING" && currentTurn === viewerSeat && legalCards.some((c) => isSameCard(c, card));
    const isSel = cardsFaceUp && state.selectedCard !== null && isSameCard(state.selectedCard, card);
    const wrap = el("div", {
      class: "hand-card-wrap",
      style: `left:${startX + idx * step}px;z-index:${isSel ? 100 : idx + 1};`
    });
    const cardEl = renderCard(card, {
      faceUp: cardsFaceUp,
      legal: phase === "PLAYING" && currentTurn === viewerSeat && cardsFaceUp ? isLegal : true,
      selected: isSel,
      jokerMode
    });
    wrap.append(cardEl);

    if (cardsFaceUp) {
      let dragging = false, moved = false, startPx = 0, startPy = 0, dx = 0, dy = 0;
      wrap.onpointerdown = (e: PointerEvent) => {
        if (!isLegal) return;
        sound.unlock();
        dragging = true; moved = false;
        startPx = e.clientX; startPy = e.clientY;
        dx = 0; dy = 0;
        wrap.setPointerCapture(e.pointerId);
        wrap.style.zIndex = "200";
      };
      wrap.onpointermove = (e: PointerEvent) => {
        if (!dragging) return;
        dx = e.clientX - startPx;
        dy = e.clientY - startPy;
        if (Math.hypot(dx, dy) > 8) moved = true;
        if (moved) {
          const rot = Math.max(-12, Math.min(12, dx / 14));
          wrap.style.transform = `translate(${dx}px, ${Math.min(28, dy)}px) scale(1.1) rotate(${rot}deg)`;
        }
      };
      wrap.onpointerup = () => {
        if (!dragging) return;
        dragging = false;
        wrap.style.transform = "";
        wrap.style.zIndex = String(isSel ? 100 : idx + 1);
        if (moved) {
          const dist = Math.hypot(dx, dy);
          if (dy <= -32 || (dist >= 56 && dy < 12)) {
            if (isOnline) net.playCard(ot!.stateSeq, card);
            else playLocalCard(card);
          }
        }
      };
      wrap.onclick = () => {
        if (moved) return;
        if (phase !== "PLAYING" || currentTurn !== viewerSeat) return;
        if (!isLegal) {
          showToast(trick.plays.length === 0 && !spadesBroken ? "Spades not broken yet!" : "Must follow lead suit!");
          return;
        }
        if (isSel) {
          if (isOnline) net.playCard(ot!.stateSeq, card);
          else playLocalCard(card);
        } else {
          state.selectedCard = card;
          sound.playSlide();
          render();
        }
      };
    }
    fan.append(wrap);
  });
  south.append(fan);
  felt.append(south);
  root.append(felt);

  // Round End / Game Over Modal
  if (phase === "ROUND_ENDED" || phase === "GAME_OVER") {
    root.append(renderScoreModal(isOnline));
  }
  return root;
}

function renderScoreModal(isOnline: boolean): HTMLElement {
  const bd = el("div", { class: "modal-backdrop" });
  const card = el("div", { class: "modal-card" });
  const phase = isOnline ? state.onlineTable!.phase : state.localGame!.phase;
  const isOver = phase === "GAME_OVER";
  const isCut = (isOnline ? state.onlineTable!.gameMode : state.localGame!.gameMode) === "CUTTHROAT";
  const boston = isOnline ? state.onlineTable!.isFirstHandBoston : state.localGame!.isFirstHandBoston;
  const names = isOnline ? state.onlineTable!.playerNames : state.localGame!.playerNames;

  card.append(el("h2", {}, isOver ? (boston ? "🏆 FIRST-HAND BOSTON WIN!" : "🏆 GAME OVER") : "ROUND SUMMARY"));
  const tbl = el("table", { class: "score-table" });
  tbl.append(el("thead", {}, el("tr", {}, el("th", {}, isCut ? "Player" : "Team"), el("th", {}, "Round"), el("th", {}, "Total"), el("th", {}, "Bags"))));
  const tbody = el("tbody");
  if (isCut) {
    const sum = isOnline ? state.onlineTable!.cutthroatRoundSummary : state.localGame!.cutthroatRoundSummary;
    ALL_SEATS.forEach((pos) => {
      const r = sum?.[pos];
      if (!r) return;
      tbody.append(el("tr", {}, el("td", {}, names[pos] ?? pos), el("td", {}, `${r.roundTotal >= 0 ? "+" : ""}${r.roundTotal}`), el("td", {}, String(r.newTotalScore)), el("td", {}, String(r.newCumulativeBags))));
    });
  } else {
    const sum = isOnline ? state.onlineTable!.roundSummary : state.localGame!.roundSummary;
    (["NORTH_SOUTH", "EAST_WEST"] as Team[]).forEach((tm) => {
      const r = sum?.[tm];
      if (!r) return;
      const lbl = tm === "NORTH_SOUTH" ? "NS (Us)" : "EW (Them)";
      tbody.append(el("tr", {}, el("td", {}, lbl), el("td", {}, `${r.roundTotal >= 0 ? "+" : ""}${r.roundTotal}`), el("td", {}, String(r.newTotalScore)), el("td", {}, `${r.newCumulativeBags}/10`)));
    });
  }
  tbl.append(tbody);
  card.append(tbl);

  const isHost = !isOnline || state.onlineRoom?.hostSeat === state.mySeat;
  const btns = el("div", { style: "display:flex;gap:8px;" });
  const exit = el("button", { class: "btn btn-danger", style: "flex:1;" }, isOnline ? "Exit & Disconnect" : "Back to Lobby");
  exit.onclick = () => {
    if (isOnline) exitAndDisconnectRoom();
    else { clearTimers(); state.screen = "LOBBY"; render(); }
  };
  btns.append(exit);
  if (isHost) {
    const next = el("button", { class: "btn btn-gold", style: "flex:1.4;" }, isOver ? "↻ REMATCH" : "▶ NEXT ROUND");
    next.onclick = () => {
      if (isOnline) {
        if (isOver) net.rematch(); else net.nextRound();
      } else {
        if (isOver) rematchLocal(); else startNextLocalRound();
      }
    };
    btns.append(next);
  }
  card.append(btns);
  bd.append(card);
  return bd;
}

function renderSettingsModal(): HTMLElement {
  const bd = el("div", { class: "modal-backdrop" });
  const card = el("div", { class: "modal-card" });
  card.append(el("h2", {}, "⚙️ GAME SETTINGS"));

  const tRow = el("div", { class: "pill-row", style: "margin-bottom:8px;" });
  (["CLASSIC_WOOD", "CASINO_ROYAL", "STEEL_LOUNGE"] as TableTheme[]).forEach((th) => {
    const b = el("button", { class: `pill ${state.prefs.tableTheme === th ? "selected" : ""}` }, TABLE_THEME_META[th].label);
    b.onclick = () => updatePref("tableTheme", th);
    tRow.append(b);
  });
  card.append(el("div", { class: "section-label" }, "TABLE THEME"), tRow);

  const sRow = el("div", { class: "toggle-row" });
  sRow.append(el("div", { class: "toggle-title" }, "Sound Effects"), el("div", { class: state.prefs.isMuted ? "status-off" : "status-on" }, state.prefs.isMuted ? "MUTED" : "ON"));
  sRow.onclick = () => updatePref("isMuted", !state.prefs.isMuted);
  card.append(sRow);

  const aRow = el("div", { class: "toggle-row" });
  aRow.append(el("div", { class: "toggle-title" }, "Animations"), el("div", { class: state.prefs.animationsEnabled ? "status-on" : "status-off" }, state.prefs.animationsEnabled ? "ON" : "OFF"));
  aRow.onclick = () => updatePref("animationsEnabled", !state.prefs.animationsEnabled);
  card.append(aRow);

  if (state.isOnlineMatch && state.onlineRoom) {
    const sh = el("button", { class: "btn btn-blue btn-block", style: "margin-top:10px;" }, `📤 Share Invite (${state.onlineRoom.roomCode})`);
    sh.onclick = () => { void shareInvite(state.onlineRoom!.roomCode, state.onlineRoom!.inviteUrl); };
    card.append(sh);
  }

  const leave = el("button", { class: "btn btn-danger btn-block", style: "margin-top:8px;" },
    state.isOnlineMatch ? "🚪 Exit & Disconnect (Bot Takes Seat)" : "👤 Back to Lobby"
  );
  leave.onclick = () => {
    state.showSettings = false;
    if (state.isOnlineMatch) exitAndDisconnectRoom();
    else { clearTimers(); state.screen = "LOBBY"; render(); }
  };
  const done = el("button", { class: "btn btn-gold btn-block", style: "margin-top:8px;" }, "DONE");
  done.onclick = () => { state.showSettings = false; render(); };
  card.append(leave, done);
  bd.append(card);
  bd.onclick = (e) => { if (e.target === bd) { state.showSettings = false; render(); } };
  return bd;
}

function renderRulesModal(): HTMLElement {
  const bd = el("div", { class: "modal-backdrop" });
  const card = el("div", { class: "modal-card" });
  card.append(el("h2", {}, "📖 GAME RULES"));
  (["STANDARD", "MIRROR", "SUICIDE", "WHIZ", "CUTTHROAT"] as GameMode[]).forEach((m) => {
    card.append(
      el("div", { style: "margin-bottom:10px;" },
        el("div", { style: "color:#ffd700;font-weight:900;font-size:12.5px;" }, GAME_MODE_META[m].label),
        el("div", { style: "color:#dce9e2;font-size:11.5px;line-height:1.45;" }, GAME_MODE_META[m].rules)
      )
    );
  });
  const done = el("button", { class: "btn btn-gold btn-block" }, "CLOSE");
  done.onclick = () => { state.showRules = false; render(); };
  card.append(done);
  bd.append(card);
  bd.onclick = (e) => { if (e.target === bd) { state.showRules = false; render(); } };
  return bd;
}

function renderStatsModal(): HTMLElement {
  const p = activeProfile();
  const bd = el("div", { class: "modal-backdrop" });
  const card = el("div", { class: "modal-card" });
  card.append(el("h2", {}, `📊 ${p?.username ?? "Player"} Stats`));
  if (p) {
    const tbl = el("table", { class: "score-table" });
    tbl.append(el("thead", {}, el("tr", {}, el("th", {}, "Mode"), el("th", {}, "W–L"), el("th", {}, "Nil"), el("th", {}, "Boston"))));
    const tbody = el("tbody");
    tbody.append(el("tr", {}, el("td", {}, "Overall"), el("td", {}, `${p.stats.wins}–${p.stats.losses}`), el("td", {}, `${p.stats.nilMade}/${p.stats.nilAttempted}`), el("td", {}, String(p.stats.bostons))));
    (["STANDARD", "MIRROR", "SUICIDE", "WHIZ", "CUTTHROAT"] as GameMode[]).forEach((m) => {
      const s = p.statsByMode?.[m];
      if (!s) return;
      tbody.append(el("tr", {}, el("td", {}, GAME_MODE_META[m].label), el("td", {}, `${s.wins}–${s.losses}`), el("td", {}, `${s.nilMade}/${s.nilAttempted}`), el("td", {}, String(s.bostons))));
    });
    tbl.append(tbody);
    card.append(tbl);
  }
  const done = el("button", { class: "btn btn-gold btn-block" }, "CLOSE");
  done.onclick = () => { state.showStats = false; render(); };
  card.append(done);
  bd.append(card);
  bd.onclick = (e) => { if (e.target === bd) { state.showStats = false; render(); } };
  return bd;
}

// Initial render
render();

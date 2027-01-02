import type { GameMode, ModeStats, OnlineCredentials, PlayerProfile, UserPreferences } from "./types";

const PREFS_KEY = "hollahard_spades_prefs_v1";
const PROFILES_KEY = "hollahard_spades_profiles_v1";
const ACTIVE_PROFILE_KEY = "hollahard_spades_active_profile_v1";
const ONLINE_CREDS_KEY = "hollahard_spades_online_creds_v1";

export const DEFAULT_PREFS: UserPreferences = {
  gameMode: "STANDARD",
  jokerMode: "NONE",
  cutthroatBagLimit: 10,
  aiDifficulty: "HARD",
  targetWinningScore: 500,
  tableTheme: "CLASSIC_WOOD",
  turnTimerEnabledInSolo: false,
  turnTimerDurationSeconds: 18,
  isMuted: false,
  animationsEnabled: true,
  gameSpeed: "SLOW"
};

export function emptyStats(): ModeStats {
  return { gamesPlayed: 0, wins: 0, losses: 0, nilAttempted: 0, nilMade: 0, bostons: 0 };
}

export function loadPrefs(): UserPreferences {
  try {
    const raw = localStorage.getItem(PREFS_KEY);
    if (!raw) return { ...DEFAULT_PREFS };
    return { ...DEFAULT_PREFS, ...JSON.parse(raw) };
  } catch {
    return { ...DEFAULT_PREFS };
  }
}

export function savePrefs(prefs: UserPreferences): void {
  try {
    localStorage.setItem(PREFS_KEY, JSON.stringify(prefs));
  } catch {
    // ignore quota errors
  }
}

export function loadProfiles(): PlayerProfile[] {
  try {
    const raw = localStorage.getItem(PROFILES_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

export function saveProfiles(profiles: PlayerProfile[]): void {
  try {
    localStorage.setItem(PROFILES_KEY, JSON.stringify(profiles));
  } catch {
    // ignore
  }
}

export function getActiveProfileId(): string | null {
  try {
    return localStorage.getItem(ACTIVE_PROFILE_KEY);
  } catch {
    return null;
  }
}

export function setActiveProfileId(id: string | null): void {
  try {
    if (id) localStorage.setItem(ACTIVE_PROFILE_KEY, id);
    else localStorage.removeItem(ACTIVE_PROFILE_KEY);
  } catch {
    // ignore
  }
}

export function createProfile(username: string): PlayerProfile | string {
  const clean = username.trim().slice(0, 16);
  if (clean.length < 2) return "Username must be 2–16 characters.";
  const profiles = loadProfiles();
  if (profiles.some((p) => p.username.toLowerCase() === clean.toLowerCase())) {
    return "A profile with that name already exists.";
  }
  const profile: PlayerProfile = {
    id: `p_${Date.now()}_${Math.random().toString(36).slice(2, 8)}`,
    username: clean,
    createdAt: Date.now(),
    stats: emptyStats(),
    statsByMode: {}
  };
  profiles.push(profile);
  saveProfiles(profiles);
  setActiveProfileId(profile.id);
  return profile;
}

export function deleteProfile(id: string): void {
  const remaining = loadProfiles().filter((p) => p.id !== id);
  saveProfiles(remaining);
  if (getActiveProfileId() === id) {
    setActiveProfileId(remaining[0]?.id ?? null);
  }
}

export function recordMatchResult(
  profileId: string,
  mode: GameMode,
  won: boolean,
  nilAttempted: number,
  nilMade: number,
  boston: boolean
): void {
  const profiles = loadProfiles();
  const idx = profiles.findIndex((p) => p.id === profileId);
  if (idx < 0) return;
  const p = profiles[idx];
  const bump = (s: ModeStats): ModeStats => ({
    gamesPlayed: s.gamesPlayed + 1,
    wins: s.wins + (won ? 1 : 0),
    losses: s.losses + (won ? 0 : 1),
    nilAttempted: s.nilAttempted + nilAttempted,
    nilMade: s.nilMade + nilMade,
    bostons: s.bostons + (boston ? 1 : 0)
  });
  p.stats = bump(p.stats ?? emptyStats());
  p.statsByMode = p.statsByMode ?? {};
  p.statsByMode[mode] = bump(p.statsByMode[mode] ?? emptyStats());
  saveProfiles(profiles);
}

export function loadOnlineCreds(): OnlineCredentials | null {
  try {
    const raw = localStorage.getItem(ONLINE_CREDS_KEY);
    if (!raw) return null;
    return JSON.parse(raw);
  } catch {
    return null;
  }
}

export function saveOnlineCreds(creds: OnlineCredentials | null): void {
  try {
    if (creds) localStorage.setItem(ONLINE_CREDS_KEY, JSON.stringify(creds));
    else localStorage.removeItem(ONLINE_CREDS_KEY);
  } catch {
    // ignore
  }
}

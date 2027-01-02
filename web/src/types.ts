export type Suit = "CLUBS" | "DIAMONDS" | "HEARTS" | "SPADES";
export type Rank =
  | "TWO" | "THREE" | "FOUR" | "FIVE" | "SIX" | "SEVEN" | "EIGHT"
  | "NINE" | "TEN" | "JACK" | "QUEEN" | "KING" | "ACE"
  | "LITTLE_JOKER" | "BIG_JOKER";

export type JokerMode = "NONE" | "TWO_JOKERS" | "THREE_JOKERS_DEUCE";
export type GameMode = "STANDARD" | "MIRROR" | "SUICIDE" | "WHIZ" | "CUTTHROAT";
export type AiDifficulty = "EASY" | "MEDIUM" | "HARD";
export type PlayerPosition = "SOUTH" | "WEST" | "NORTH" | "EAST";
export type Team = "NORTH_SOUTH" | "EAST_WEST";
export type GamePhase = "DEALING" | "BIDDING" | "PLAYING" | "ROUND_ENDED" | "GAME_OVER";
export type SeatMode = "BOT_FILL" | "RESERVED_OPEN";
export type DisconnectPolicy = "AUTO_BOT_30S" | "AUTO_BOT_60S" | "PAUSE_FOR_RECONNECT";
export type TableTheme = "CLASSIC_WOOD" | "CASINO_ROYAL" | "STEEL_LOUNGE";
export type GameSpeed = "VERY_SLOW" | "SLOW" | "NORMAL" | "INSTANT";
export type AppScreen = "WELCOME" | "LOBBY" | "TABLE";
export type LobbyTab = "LOCAL" | "FRIENDS" | "GUEST";

export interface Card {
  suit: Suit;
  rank: Rank;
}

export interface WireBid {
  kind: "REGULAR" | "NIL" | "BLIND_NIL";
  tricks: number;
}

export interface PlayedCard {
  player: PlayerPosition;
  card: Card;
}

export interface Trick {
  trickNumber: number;
  plays: PlayedCard[];
}

export interface TeamRoundScore {
  team: Team;
  contractBid: number;
  regularTricksWon: number;
  nilMade: boolean | null;
  nilBonusOrPenalty: number;
  contractPoints: number;
  bagPoints: number;
  bagPenalty: number;
  roundTotal: number;
  newTotalScore: number;
  newCumulativeBags: number;
}

export interface PlayerRoundScore {
  player: PlayerPosition;
  contractBid: number;
  tricksWon: number;
  nilMade: boolean | null;
  nilBonusOrPenalty: number;
  contractPoints: number;
  bagPoints: number;
  bagPenalty: number;
  roundTotal: number;
  newTotalScore: number;
  newCumulativeBags: number;
}

export interface RoomHouseRules {
  gameMode: GameMode;
  jokerMode: JokerMode;
  cutthroatBagLimit: number;
  targetWinningScore: number;
  allowNil: boolean;
  allowBlindNil: boolean;
  bagPenaltyEnabled: boolean;
  firstHandBoston: boolean;
}

export interface RoomSeatInfo {
  seat: PlayerPosition;
  displayName: string;
  isHuman: boolean;
  isBot: boolean;
  seatMode: SeatMode;
  isConnected: boolean;
}

export interface RoomLobbyState {
  roomCode: string;
  inviteUrl: string;
  hostSeat: PlayerPosition;
  houseRules: RoomHouseRules;
  disconnectPolicy: DisconnectPolicy;
  hasPasscode: boolean;
  seats: RoomSeatInfo[];
  matchStarted: boolean;
}

export interface SanitizedTableState {
  roomCode: string;
  stateSeq: number;
  mySeat: PlayerPosition;
  gameMode: GameMode;
  aiDifficulty: AiDifficulty;
  targetWinningScore: number;
  houseRules: RoomHouseRules;
  disconnectPolicy: DisconnectPolicy;
  turnTimerDurationSeconds: number;
  roundNumber: number;
  phase: GamePhase;
  dealer: PlayerPosition;
  currentTurn: PlayerPosition;
  myHand: Card[];
  seatCardCounts: Record<PlayerPosition, number>;
  bids: Partial<Record<PlayerPosition, WireBid>>;
  currentTrick: Trick;
  completedTrickCount: number;
  tricksWon: Record<PlayerPosition, number>;
  spadesBroken: boolean;
  teamScores: Record<Team, number>;
  cumulativeBags: Record<Team, number>;
  roundSummary: Partial<Record<Team, TeamRoundScore>> | null;
  winningTeam: Team | null;
  playerScores: Record<PlayerPosition, number>;
  playerBags: Record<PlayerPosition, number>;
  cutthroatRoundSummary: Partial<Record<PlayerPosition, PlayerRoundScore>> | null;
  winningPlayer: PlayerPosition | null;
  isFirstHandBoston: boolean;
  playerNames: Record<PlayerPosition, string>;
  remainingTurnSeconds: number | null;
  isTramAdvisory: boolean;
  pausedForSeat: PlayerPosition | null;
  pausedReason: string | null;
  botTakeoverCountdownSeconds: number | null;
}

export interface BoothAuthResponse {
  userId: string;
  displayName: string;
  authProvider: string;
  accessToken: string;
  refreshToken: string;
  expiresAtEpochMs: number;
}

export interface OnlineCredentials {
  userId: string;
  displayName: string;
  accessToken: string;
  refreshToken: string;
  expiresAtEpochMs: number;
  serverUrl: string;
  lastRoomCode?: string | null;
  lastReconnectToken?: string | null;
}

export interface ModeStats {
  gamesPlayed: number;
  wins: number;
  losses: number;
  nilAttempted: number;
  nilMade: number;
  bostons: number;
}

export interface PlayerProfile {
  id: string;
  username: string;
  createdAt: number;
  stats: ModeStats;
  statsByMode: Partial<Record<GameMode, ModeStats>>;
}

export interface UserPreferences {
  gameMode: GameMode;
  jokerMode: JokerMode;
  cutthroatBagLimit: number;
  aiDifficulty: AiDifficulty;
  targetWinningScore: number;
  tableTheme: TableTheme;
  turnTimerEnabledInSolo: boolean;
  turnTimerDurationSeconds: number;
  isMuted: boolean;
  animationsEnabled: boolean;
  gameSpeed: GameSpeed;
}

export interface LocalGameState {
  gameMode: GameMode;
  jokerMode: JokerMode;
  cutthroatBagLimit: number;
  aiDifficulty: AiDifficulty;
  targetWinningScore: number;
  turnTimerEnabledInSolo: boolean;
  turnTimerDurationSeconds: number;
  biddingTimerDurationSeconds: number;
  roundNumber: number;
  phase: GamePhase;
  dealer: PlayerPosition;
  currentTurn: PlayerPosition;
  hands: Record<PlayerPosition, Card[]>;
  bids: Partial<Record<PlayerPosition, WireBid>>;
  currentTrick: Trick;
  completedTricks: Trick[];
  tricksWon: Record<PlayerPosition, number>;
  spadesBroken: boolean;
  teamScores: Record<Team, number>;
  cumulativeBags: Record<Team, number>;
  roundSummary: Partial<Record<Team, TeamRoundScore>> | null;
  winningTeam: Team | null;
  playerScores: Record<PlayerPosition, number>;
  playerBags: Record<PlayerPosition, number>;
  cutthroatRoundSummary: Partial<Record<PlayerPosition, PlayerRoundScore>> | null;
  winningPlayer: PlayerPosition | null;
  isFirstHandBoston: boolean;
  playerNames: Record<PlayerPosition, string>;
}

export const ALL_SEATS: PlayerPosition[] = ["SOUTH", "WEST", "NORTH", "EAST"];

export const GAME_SPEED_CONFIG: Record<GameSpeed, { label: string; delayMs: number; dwellMs: number; sweepMs: number }> = {
  VERY_SLOW: { label: "0.1x", delayMs: 3200, dwellMs: 1300, sweepMs: 600 },
  SLOW: { label: "0.3x", delayMs: 1600, dwellMs: 800, sweepMs: 400 },
  NORMAL: { label: "1x", delayMs: 650, dwellMs: 450, sweepMs: 250 },
  INSTANT: { label: "⚡", delayMs: 0, dwellMs: 0, sweepMs: 0 }
};

export const GAME_MODE_META: Record<GameMode, { label: string; shortDesc: string; rules: string }> = {
  STANDARD: {
    label: "Standard",
    shortDesc: "2v2 partnership, classic Spades bidding & scoring.",
    rules: "Partners bid back-to-back and combine contracts. Made bid = 10/trick + 1/bag. Set = −10/bid. 10 bags = −100 pts. Nil = ±100, Blind Nil (Round 2+, score ≤ 0 or down 100+) = ±200. First-hand Boston (13 books) wins immediately."
  },
  MIRROR: {
    label: "Mirror",
    shortDesc: "Each player must bid exact number of Spades held.",
    rules: "No choosing your bid—every player automatically bids their exact count of Spades (including Jokers if enabled). No Nil or Blind Nil. All other classic rules apply."
  },
  SUICIDE: {
    label: "Suicide",
    shortDesc: "One partner MUST bid Nil every round.",
    rules: "Per team, one partner bids Nil and the other bids a regular trick count (minimum 4 if allowed). If the first partner bids regular, the second partner must bid Nil."
  },
  WHIZ: {
    label: "Whiz",
    shortDesc: "Bid exact number of Spades held, OR bid Nil.",
    rules: "On your turn you may only bid your exact Spade count (including Jokers) or Nil (0). If you hold 0 Spades, you bid Nil."
  },
  CUTTHROAT: {
    label: "Cutthroat",
    shortDesc: "Solo free-for-all: every player for themselves.",
    rules: "No partnerships—4 players each bid clockwise individually and score for themselves. Nil = ±100, Blind Nil (Round 2+, score ≤ 0 or down 100+) = ±200. Bag penalty (−100) triggers at 10 or 5 bags."
  }
};

export const JOKER_MODE_META: Record<JokerMode, { label: string; desc: string }> = {
  NONE: { label: "No Jokers", desc: "Classic 52-card deck (A♠ is highest trump)." },
  TWO_JOKERS: { label: "2 Jokers", desc: "Big Joker > Little Joker > A♠… (removes 2♣, 2♥)." },
  THREE_JOKERS_DEUCE: { label: "3 Jokers", desc: "Big Joker > Little Joker > 2♠ > A♠… (removes 2♣, 2♥)." }
};

export const TABLE_THEME_META: Record<TableTheme, { label: string; desc: string }> = {
  CLASSIC_WOOD: { label: "Classic Wood", desc: "Light wood table, poker green felt & navy scoreboard." },
  CASINO_ROYAL: { label: "Casino Royal", desc: "Walnut rail, emerald felt & ornate gold centerpiece." },
  STEEL_LOUNGE: { label: "Steel Lounge", desc: "Brushed steel frame, midnight slate & silver ring." }
};

export const SUIT_SYMBOL: Record<Suit, string> = {
  CLUBS: "♣",
  DIAMONDS: "♦",
  HEARTS: "♥",
  SPADES: "♠"
};

export const RANK_SHORT: Record<Rank, string> = {
  TWO: "2", THREE: "3", FOUR: "4", FIVE: "5", SIX: "6", SEVEN: "7", EIGHT: "8",
  NINE: "9", TEN: "10", JACK: "J", QUEEN: "Q", KING: "K", ACE: "A",
  LITTLE_JOKER: "LJ", BIG_JOKER: "BJ"
};

export const RANK_VALUE: Record<Rank, number> = {
  TWO: 2, THREE: 3, FOUR: 4, FIVE: 5, SIX: 6, SEVEN: 7, EIGHT: 8,
  NINE: 9, TEN: 10, JACK: 11, QUEEN: 12, KING: 13, ACE: 14,
  LITTLE_JOKER: 15, BIG_JOKER: 16
};

export const NEXT_SEAT: Record<PlayerPosition, PlayerPosition> = {
  SOUTH: "WEST",
  WEST: "NORTH",
  NORTH: "EAST",
  EAST: "SOUTH"
};

export const PREV_SEAT: Record<PlayerPosition, PlayerPosition> = {
  SOUTH: "EAST",
  EAST: "NORTH",
  NORTH: "WEST",
  WEST: "SOUTH"
};

export const PARTNER_SEAT: Record<PlayerPosition, PlayerPosition> = {
  SOUTH: "NORTH",
  NORTH: "SOUTH",
  EAST: "WEST",
  WEST: "EAST"
};

export function seatTeam(pos: PlayerPosition): Team {
  return pos === "SOUTH" || pos === "NORTH" ? "NORTH_SOUTH" : "EAST_WEST";
}

export function oppTeam(team: Team): Team {
  return team === "NORTH_SOUTH" ? "EAST_WEST" : "NORTH_SOUTH";
}

export function teamMembers(team: Team): [PlayerPosition, PlayerPosition] {
  return team === "NORTH_SOUTH" ? ["SOUTH", "NORTH"] : ["WEST", "EAST"];
}

export function cardKey(c: Card): string {
  return `${c.rank}_${c.suit}`;
}

export function isSameCard(a: Card, b: Card): boolean {
  return a.suit === b.suit && a.rank === b.rank;
}

export function isJoker(c: Card): boolean {
  return c.rank === "BIG_JOKER" || c.rank === "LITTLE_JOKER";
}

export function isSpade(c: Card): boolean {
  return c.suit === "SPADES";
}

export function trumpStrength(c: Card, jokerMode: JokerMode): number {
  if (!isSpade(c)) return RANK_VALUE[c.rank];
  if (c.rank === "BIG_JOKER") return 17;
  if (c.rank === "LITTLE_JOKER") return 16;
  if (c.rank === "TWO" && jokerMode === "THREE_JOKERS_DEUCE") return 15;
  return RANK_VALUE[c.rank];
}

export function formatBid(bid: WireBid | undefined): string {
  if (!bid) return "—";
  if (bid.kind === "NIL") return "NIL";
  if (bid.kind === "BLIND_NIL") return "B.NIL";
  return String(bid.tricks);
}

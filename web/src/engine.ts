import type {
  AiDifficulty,
  Card,
  GameMode,
  JokerMode,
  LocalGameState,
  PlayerPosition,
  PlayerRoundScore,
  Rank,
  Suit,
  Team,
  TeamRoundScore,
  Trick,
  WireBid
} from "./types";
import {
  ALL_SEATS,
  NEXT_SEAT,
  PARTNER_SEAT,
  RANK_VALUE,
  isJoker,
  isSameCard,
  isSpade,
  oppTeam,
  seatTeam,
  teamMembers,
  trumpStrength
} from "./types";

const BASE_SUITS: Suit[] = ["CLUBS", "DIAMONDS", "HEARTS", "SPADES"];
const BASE_RANKS: Rank[] = [
  "TWO", "THREE", "FOUR", "FIVE", "SIX", "SEVEN", "EIGHT",
  "NINE", "TEN", "JACK", "QUEEN", "KING", "ACE"
];

const BOT_NAMES = [
  "Marcus", "Derrick", "Andre", "Terrence", "Malik", "Brandon", "Devon",
  "Cedric", "Charles", "Russell", "Derrell", "Kenny", "Trevor", "Lamar",
  "Latoya", "Brenda", "Ruth", "Claudia", "Cynthia", "Denise", "Lucy",
  "Felicia", "Gloria", "Jocelyn", "Nancy", "Miranda", "Monica", "Nadine",
  "Rhonda", "Simone", "Teresa", "Valerie", "Vanessa", "Rosa", "Yvonne"
];

export function assignTableNames(humanName: string): Record<PlayerPosition, string> {
  const pool = BOT_NAMES.filter((n) => n.toLowerCase() !== humanName.trim().toLowerCase());
  for (let i = pool.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1));
    [pool[i], pool[j]] = [pool[j], pool[i]];
  }
  return {
    SOUTH: humanName.trim() || "You",
    WEST: pool[0] ?? "Left",
    NORTH: pool[1] ?? "Partner",
    EAST: pool[2] ?? "Right"
  };
}

export function buildDeck(jokerMode: JokerMode): Card[] {
  const cards: Card[] = [];
  for (const suit of BASE_SUITS) {
    for (const rank of BASE_RANKS) {
      if (jokerMode !== "NONE" && ((suit === "CLUBS" && rank === "TWO") || (suit === "HEARTS" && rank === "TWO"))) {
        continue;
      }
      cards.push({ suit, rank });
    }
  }
  if (jokerMode !== "NONE") {
    cards.push({ suit: "SPADES", rank: "LITTLE_JOKER" });
    cards.push({ suit: "SPADES", rank: "BIG_JOKER" });
  }
  for (let i = cards.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1));
    [cards[i], cards[j]] = [cards[j], cards[i]];
  }
  return cards;
}

export function sortHandAlternating(cards: Card[], jokerMode: JokerMode): Card[] {
  if (cards.length <= 1) return [...cards];
  const present = Array.from(new Set(cards.map((c) => c.suit)));
  const blacks = present.filter((s) => s === "SPADES" || s === "CLUBS").sort((a) => (a === "SPADES" ? -1 : 1));
  const reds = present.filter((s) => s === "HEARTS" || s === "DIAMONDS").sort((a) => (a === "HEARTS" ? -1 : 1));
  const suitOrder: Suit[] = [];
  let bi = 0, ri = 0, expectBlack = blacks.length >= reds.length;
  while (bi < blacks.length || ri < reds.length) {
    if (expectBlack && bi < blacks.length) {
      suitOrder.push(blacks[bi++]);
      expectBlack = false;
    } else if (!expectBlack && ri < reds.length) {
      suitOrder.push(reds[ri++]);
      expectBlack = true;
    } else if (bi < blacks.length) {
      suitOrder.push(blacks[bi++]);
    } else {
      suitOrder.push(reds[ri++]);
    }
  }
  return [...cards].sort((a, b) => {
    const si = suitOrder.indexOf(a.suit) - suitOrder.indexOf(b.suit);
    if (si !== 0) return si;
    return trumpStrength(a, jokerMode) - trumpStrength(b, jokerMode);
  });
}

export function getLegalCards(hand: Card[], trick: Trick, spadesBroken: boolean): Card[] {
  if (trick.plays.length === 0) {
    if (spadesBroken) return [...hand];
    const nonSpades = hand.filter((c) => !isSpade(c));
    return nonSpades.length > 0 ? nonSpades : [...hand];
  }
  const leadSuit = trick.plays[0].card.suit;
  const matching = hand.filter((c) => c.suit === leadSuit);
  return matching.length > 0 ? matching : [...hand];
}

export function resolveCurrentWinner(trick: Trick, jokerMode: JokerMode) {
  const leadSuit = trick.plays[0].card.suit;
  let best = trick.plays[0];
  for (let i = 1; i < trick.plays.length; i++) {
    const p = trick.plays[i];
    if (isSpade(p.card) && !isSpade(best.card)) {
      best = p;
    } else if (isSpade(p.card) && isSpade(best.card)) {
      if (trumpStrength(p.card, jokerMode) > trumpStrength(best.card, jokerMode)) best = p;
    } else if (!isSpade(best.card) && p.card.suit === leadSuit) {
      if (trumpStrength(p.card, jokerMode) > trumpStrength(best.card, jokerMode)) best = p;
    }
  }
  return best;
}

export function isBlindNilAllowed(
  gameMode: GameMode,
  roundNumber: number,
  seat: PlayerPosition,
  teamScores: Record<Team, number>,
  playerScores: Record<PlayerPosition, number>
): boolean {
  if (roundNumber <= 1) return false;
  if (gameMode !== "STANDARD" && gameMode !== "CUTTHROAT") return false;
  if (gameMode === "CUTTHROAT") {
    const my = playerScores[seat] ?? 0;
    const maxOther = Math.max(...ALL_SEATS.filter((s) => s !== seat).map((s) => playerScores[s] ?? 0));
    return my <= 0 || maxOther - my >= 100;
  }
  const myTeam = seatTeam(seat);
  const my = teamScores[myTeam] ?? 0;
  const opp = teamScores[oppTeam(myTeam)] ?? 0;
  return my <= 0 || opp - my >= 100;
}

export function getLegalBids(
  hand: Card[],
  seat: PlayerPosition,
  bids: Partial<Record<PlayerPosition, WireBid>>,
  gameMode: GameMode,
  teamScores: Record<Team, number>,
  playerScores: Record<PlayerPosition, number>,
  roundNumber: number
): WireBid[] {
  const spadeCount = hand.filter((c) => isSpade(c)).length;
  if (gameMode === "MIRROR") {
    return [spadeCount === 0 ? { kind: "NIL", tricks: 0 } : { kind: "REGULAR", tricks: spadeCount }];
  }
  if (gameMode === "WHIZ") {
    const res: WireBid[] = [{ kind: "NIL", tricks: 0 }];
    if (spadeCount > 0) res.push({ kind: "REGULAR", tricks: spadeCount });
    return res;
  }
  if (gameMode === "SUICIDE") {
    const partnerBid = bids[PARTNER_SEAT[seat]];
    if (partnerBid) {
      if (partnerBid.kind === "NIL") {
        return Array.from({ length: 13 }, (_, i) => ({ kind: "REGULAR" as const, tricks: i + 1 }));
      }
      return [{ kind: "NIL", tricks: 0 }];
    }
    return [
      { kind: "NIL", tricks: 0 },
      ...Array.from({ length: 13 }, (_, i) => ({ kind: "REGULAR" as const, tricks: i + 1 }))
    ];
  }
  const list: WireBid[] = [{ kind: "NIL", tricks: 0 }];
  if (isBlindNilAllowed(gameMode, roundNumber, seat, teamScores, playerScores)) {
    list.push({ kind: "BLIND_NIL", tricks: 0 });
  }
  for (let t = 1; t <= 13; t++) list.push({ kind: "REGULAR", tricks: t });
  return list;
}

export function estimateBid(hand: Card[], jokerMode: JokerMode): number {
  let est = 0;
  const suitCounts: Record<Suit, number> = { CLUBS: 0, DIAMONDS: 0, HEARTS: 0, SPADES: 0 };
  for (const c of hand) suitCounts[c.suit]++;
  for (const c of hand) {
    if (c.rank === "BIG_JOKER" || c.rank === "LITTLE_JOKER") {
      est += 1.0;
    } else if (isSpade(c)) {
      if (jokerMode === "THREE_JOKERS_DEUCE" && c.rank === "TWO") est += 1.0;
      else if (c.rank === "ACE") est += 0.95;
      else if (c.rank === "KING") est += 0.85;
      else if (c.rank === "QUEEN") est += 0.6;
      else if (RANK_VALUE[c.rank] >= 10 && suitCounts.SPADES >= 3) est += 0.4;
    } else {
      if (c.rank === "ACE") est += suitCounts[c.suit] <= 5 ? 0.95 : 0.7;
      else if (c.rank === "KING" && suitCounts[c.suit] >= 2 && suitCounts[c.suit] <= 5) est += 0.7;
      else if (c.rank === "QUEEN" && suitCounts[c.suit] >= 3 && suitCounts[c.suit] <= 4) est += 0.35;
    }
  }
  if (suitCounts.SPADES >= 4) {
    est += (suitCounts.SPADES - 3) * 0.45;
  }
  return Math.max(1, Math.min(13, Math.round(est)));
}

export function aiDecideBid(
  hand: Card[],
  seat: PlayerPosition,
  bids: Partial<Record<PlayerPosition, WireBid>>,
  gameMode: GameMode,
  jokerMode: JokerMode,
  teamScores: Record<Team, number>,
  playerScores: Record<PlayerPosition, number>,
  roundNumber: number
): WireBid {
  const legal = getLegalBids(hand, seat, bids, gameMode, teamScores, playerScores, roundNumber);
  if (legal.length === 1) return legal[0];
  if (gameMode === "WHIZ") {
    const sp = hand.filter((c) => isSpade(c)).length;
    if (sp <= 1 && hand.every((c) => c.rank !== "ACE" && !isJoker(c))) return { kind: "NIL", tricks: 0 };
    return legal.find((b) => b.kind === "REGULAR") ?? legal[0];
  }
  const est = estimateBid(hand, jokerMode);
  const canNil = legal.some((b) => b.kind === "NIL");
  const partnerNil = bids[PARTNER_SEAT[seat]]?.kind === "NIL" || bids[PARTNER_SEAT[seat]]?.kind === "BLIND_NIL";
  if (
    canNil &&
    !partnerNil &&
    hand.filter((c) => isSpade(c)).length <= 2 &&
    hand.every((c) => !isJoker(c) && !(isSpade(c) && RANK_VALUE[c.rank] >= 10) && c.rank !== "ACE" && c.rank !== "KING")
  ) {
    return { kind: "NIL", tricks: 0 };
  }
  const chosen = legal.find((b) => b.kind === "REGULAR" && b.tricks === est);
  return chosen ?? legal.find((b) => b.kind === "REGULAR") ?? legal[0];
}

export function aiSelectPlay(
  hand: Card[],
  trick: Trick,
  legal: Card[],
  seat: PlayerPosition,
  bids: Partial<Record<PlayerPosition, WireBid>>,
  difficulty: AiDifficulty,
  jokerMode: JokerMode,
  isCutthroat: boolean
): Card {
  if (legal.length === 1) return legal[0];
  const myBid = bids[seat];
  const isNil = myBid?.kind === "NIL" || myBid?.kind === "BLIND_NIL";

  const optimalProb = difficulty === "EASY" ? 0.45 : difficulty === "MEDIUM" ? 0.75 : 1.0;
  if (!isNil && Math.random() > optimalProb) {
    return legal[Math.floor(Math.random() * legal.length)];
  }

  const byLow = [...legal].sort((a, b) => trumpStrength(a, jokerMode) - trumpStrength(b, jokerMode));
  const byHigh = [...byLow].reverse();

  // Protect own Nil / Blind Nil: duck tricks & slough highest dangerous cards safely
  if (isNil) {
    if (trick.plays.length === 0) return byLow[0];
    const currentWin = resolveCurrentWinner(trick, jokerMode);
    const losing = legal.filter((c) => {
      const test: Trick = { trickNumber: trick.trickNumber, plays: [...trick.plays, { player: seat, card: c }] };
      return resolveCurrentWinner(test, jokerMode).player !== seat;
    });
    if (losing.length > 0) {
      return [...losing].sort((a, b) => trumpStrength(b, jokerMode) - trumpStrength(a, jokerMode))[0];
    }
    // Forced to win: play lowest possible winner
    return byLow[0] ?? currentWin.card;
  }

  // Partner Nil / Blind Nil protection
  if (!isCutthroat) {
    const partner = PARTNER_SEAT[seat];
    const partnerBid = bids[partner];
    const partnerIsNil = partnerBid?.kind === "NIL" || partnerBid?.kind === "BLIND_NIL";
    if (partnerIsNil) {
      if (trick.plays.length === 0 && partnerBid?.kind === "BLIND_NIL") {
        const nonSpades = byHigh.filter((c) => !isSpade(c));
        return nonSpades[0] ?? byHigh[0];
      }
      if (trick.plays.length > 0) {
        const winNow = resolveCurrentWinner(trick, jokerMode);
        const partnerPlayed = trick.plays.some((p) => p.player === partner);
        if (winNow.player === partner || !partnerPlayed) {
          const winners = legal.filter((c) => {
            const test: Trick = { trickNumber: trick.trickNumber, plays: [...trick.plays, { player: seat, card: c }] };
            return resolveCurrentWinner(test, jokerMode).player === seat;
          });
          if (winners.length > 0) {
            return [...winners].sort((a, b) => trumpStrength(b, jokerMode) - trumpStrength(a, jokerMode))[0];
          }
        }
      }
    }
  }

  // Leading
  if (trick.plays.length === 0) {
    const nonSpades = legal.filter((c) => !isSpade(c));
    if (nonSpades.length > 0) {
      return [...nonSpades].sort((a, b) => RANK_VALUE[b.rank] - RANK_VALUE[a.rank])[0];
    }
    return byHigh[0];
  }

  // Following: let partner keep winning trick
  const winNow = resolveCurrentWinner(trick, jokerMode);
  if (!isCutthroat && seatTeam(winNow.player) === seatTeam(seat)) {
    const nonSpadesLow = byLow.filter((c) => !isSpade(c));
    return nonSpadesLow[0] ?? byLow[0];
  }

  // Otherwise win cheaply with lowest beating card, or throw lowest loser
  const winners = legal.filter((c) => {
    const test: Trick = { trickNumber: trick.trickNumber, plays: [...trick.plays, { player: seat, card: c }] };
    return resolveCurrentWinner(test, jokerMode).player === seat;
  });
  if (winners.length > 0) {
    return [...winners].sort((a, b) => trumpStrength(a, jokerMode) - trumpStrength(b, jokerMode))[0];
  }
  const nonSpadesLow = byLow.filter((c) => !isSpade(c));
  return nonSpadesLow[0] ?? byLow[0];
}

export function hasTram(state: LocalGameState, team: Team): boolean {
  if (state.gameMode === "CUTTHROAT" || state.currentTrick.plays.length > 0) return false;
  const [p1, p2] = teamMembers(team);
  const myHand = state.hands[p1] ?? [];
  if (myHand.length === 0) return false;
  const opp = oppTeam(team);
  const [o1, o2] = teamMembers(opp);
  const oppCards = [...(state.hands[o1] ?? []), ...(state.hands[o2] ?? [])];
  const oppSpades = oppCards.filter((c) => isSpade(c));
  if (oppSpades.length === 0) {
    // No enemy spades left — verify every lead suit winner is guaranteed
    return myHand.every((c) => isSpade(c));
  }
  const highestOppSpade = Math.max(...oppSpades.map((c) => trumpStrength(c, state.jokerMode)));
  const mySpades = myHand.filter((c) => isSpade(c));
  if (mySpades.length === myHand.length && mySpades.length >= oppSpades.length) {
    const sortedMy = [...mySpades].sort((a, b) => trumpStrength(b, state.jokerMode) - trumpStrength(a, state.jokerMode));
    return trumpStrength(sortedMy[0], state.jokerMode) > highestOppSpade &&
      mySpades.every((c) => trumpStrength(c, state.jokerMode) > highestOppSpade);
  }
  return false;
}

export function createInitialLocalGame(
  humanName: string,
  opts: {
    gameMode: GameMode;
    jokerMode: JokerMode;
    cutthroatBagLimit: number;
    aiDifficulty: AiDifficulty;
    targetWinningScore: number;
    turnTimerEnabledInSolo: boolean;
    turnTimerDurationSeconds: number;
  }
): LocalGameState {
  const gs: LocalGameState = {
    gameMode: opts.gameMode,
    jokerMode: opts.jokerMode,
    cutthroatBagLimit: opts.cutthroatBagLimit,
    aiDifficulty: opts.aiDifficulty,
    targetWinningScore: opts.targetWinningScore,
    turnTimerEnabledInSolo: opts.turnTimerEnabledInSolo,
    turnTimerDurationSeconds: opts.turnTimerDurationSeconds,
    biddingTimerDurationSeconds: 33,
    roundNumber: 0,
    phase: "DEALING",
    dealer: "SOUTH",
    currentTurn: "NORTH",
    hands: { SOUTH: [], WEST: [], NORTH: [], EAST: [] },
    bids: {},
    currentTrick: { trickNumber: 1, plays: [] },
    completedTricks: [],
    tricksWon: { SOUTH: 0, WEST: 0, NORTH: 0, EAST: 0 },
    spadesBroken: false,
    teamScores: { NORTH_SOUTH: 0, EAST_WEST: 0 },
    cumulativeBags: { NORTH_SOUTH: 0, EAST_WEST: 0 },
    roundSummary: null,
    winningTeam: null,
    playerScores: { SOUTH: 0, WEST: 0, NORTH: 0, EAST: 0 },
    playerBags: { SOUTH: 0, WEST: 0, NORTH: 0, EAST: 0 },
    cutthroatRoundSummary: null,
    winningPlayer: null,
    isFirstHandBoston: false,
    playerNames: assignTableNames(humanName)
  };
  return startNewRound(gs, true);
}

export function startNewRound(state: LocalGameState, isNewGame = false): LocalGameState {
  const newDealer: PlayerPosition = isNewGame ? "WEST" : NEXT_SEAT[state.dealer];
  const deck = buildDeck(state.jokerMode);
  const hands: Record<PlayerPosition, Card[]> = { SOUTH: [], WEST: [], NORTH: [], EAST: [] };
  let idx = 0;
  let seat: PlayerPosition = NEXT_SEAT[newDealer];
  while (idx < deck.length) {
    hands[seat].push(deck[idx++]);
    seat = NEXT_SEAT[seat];
  }
  const firstToBid = NEXT_SEAT[newDealer];
  return {
    ...state,
    roundNumber: isNewGame ? 1 : state.roundNumber + 1,
    phase: "BIDDING",
    dealer: newDealer,
    currentTurn: firstToBid,
    hands,
    bids: {},
    currentTrick: { trickNumber: 1, plays: [] },
    completedTricks: [],
    tricksWon: { SOUTH: 0, WEST: 0, NORTH: 0, EAST: 0 },
    spadesBroken: false,
    roundSummary: null,
    winningTeam: null,
    cutthroatRoundSummary: null,
    winningPlayer: null,
    isFirstHandBoston: false
  };
}

export function submitLocalBid(state: LocalGameState, player: PlayerPosition, bid: WireBid): LocalGameState {
  const bids = { ...state.bids, [player]: bid };
  const allIn = Object.keys(bids).length === 4;
  let nextTurn: PlayerPosition;
  if (allIn) {
    nextTurn = NEXT_SEAT[state.dealer];
  } else if (state.gameMode === "CUTTHROAT") {
    nextTurn = NEXT_SEAT[player];
  } else if (!bids[PARTNER_SEAT[player]]) {
    nextTurn = PARTNER_SEAT[player];
  } else {
    nextTurn = NEXT_SEAT[NEXT_SEAT[state.dealer]];
  }
  return {
    ...state,
    bids,
    phase: allIn ? "PLAYING" : "BIDDING",
    currentTurn: nextTurn
  };
}

export function applyLocalPlay(state: LocalGameState, player: PlayerPosition, card: Card): LocalGameState {
  const hand = state.hands[player].filter((c) => !isSameCard(c, card));
  const hands = { ...state.hands, [player]: hand };
  const leadSuit = state.currentTrick.plays[0]?.card.suit;
  const broke = !state.spadesBroken && isSpade(card) && leadSuit !== undefined && leadSuit !== "SPADES";
  const trick: Trick = {
    trickNumber: state.currentTrick.trickNumber,
    plays: [...state.currentTrick.plays, { player, card }]
  };
  return {
    ...state,
    hands,
    currentTrick: trick,
    spadesBroken: state.spadesBroken || broke,
    currentTurn: trick.plays.length === 4 ? player : NEXT_SEAT[player]
  };
}

export function resolveLocalTrick(state: LocalGameState): LocalGameState {
  const winner = resolveCurrentWinner(state.currentTrick, state.jokerMode).player;
  const tricksWon = { ...state.tricksWon, [winner]: (state.tricksWon[winner] ?? 0) + 1 };
  const completedTricks = [...state.completedTricks, state.currentTrick];
  if (completedTricks.length < 13) {
    return {
      ...state,
      tricksWon,
      completedTricks,
      currentTrick: { trickNumber: completedTricks.length + 1, plays: [] },
      currentTurn: winner
    };
  }
  return scoreLocalRound({ ...state, tricksWon, completedTricks, currentTrick: { trickNumber: 13, plays: [] } });
}

export function claimLocalTram(state: LocalGameState, team: Team): LocalGameState {
  const remaining = state.hands.SOUTH.length;
  const tricksWon = { ...state.tricksWon, SOUTH: (state.tricksWon.SOUTH ?? 0) + remaining };
  return scoreLocalRound({
    ...state,
    tricksWon,
    hands: { SOUTH: [], WEST: [], NORTH: [], EAST: [] }
  });
}

function scoreLocalRound(state: LocalGameState): LocalGameState {
  const target = state.targetWinningScore;
  const negTarget = -target;

  if (state.gameMode === "CUTTHROAT") {
    const limit = state.cutthroatBagLimit;
    const summary: Partial<Record<PlayerPosition, PlayerRoundScore>> = {};
    const playerScores = { ...state.playerScores };
    const playerBags = { ...state.playerBags };

    for (const pos of ALL_SEATS) {
      const b = state.bids[pos] ?? { kind: "REGULAR", tricks: 1 };
      const won = state.tricksWon[pos] ?? 0;
      let contractBid = 0, contractPts = 0, bagPts = 0, bagPenalty = 0, nilBonus = 0;
      let nilMade: boolean | null = null;
      let newBags = playerBags[pos] ?? 0;

      if (b.kind === "NIL" || b.kind === "BLIND_NIL") {
        const val = b.kind === "BLIND_NIL" ? 200 : 100;
        nilMade = won === 0;
        nilBonus = nilMade ? val : -val;
        if (!nilMade) {
          bagPts = won;
          newBags += won;
        }
      } else {
        contractBid = b.tricks;
        if (won >= contractBid) {
          contractPts = contractBid * 10;
          bagPts = won - contractBid;
          newBags += bagPts;
        } else {
          contractPts = -contractBid * 10;
        }
      }
      if (newBags >= limit) {
        bagPenalty = -100 * Math.floor(newBags / limit);
        newBags %= limit;
      }
      const total = contractPts + bagPts + bagPenalty + nilBonus;
      playerScores[pos] = (playerScores[pos] ?? 0) + total;
      playerBags[pos] = newBags;
      summary[pos] = {
        player: pos, contractBid, tricksWon: won, nilMade,
        nilBonusOrPenalty: nilBonus, contractPoints: contractPts,
        bagPoints: bagPts, bagPenalty, roundTotal: total,
        newTotalScore: playerScores[pos], newCumulativeBags: newBags
      };
    }

    const sorted = [...ALL_SEATS].sort((a, b) => playerScores[b] - playerScores[a]);
    const over = sorted.some((p) => playerScores[p] >= target) || sorted.some((p) => playerScores[p] <= negTarget);
    return {
      ...state,
      phase: over ? "GAME_OVER" : "ROUND_ENDED",
      playerScores,
      playerBags,
      cutthroatRoundSummary: summary,
      winningPlayer: over ? sorted[0] : null
    };
  }

  // Partnership scoring
  const summary: Partial<Record<Team, TeamRoundScore>> = {};
  const teamScores = { ...state.teamScores };
  const cumulativeBags = { ...state.cumulativeBags };
  let bostonTeam: Team | null = null;

  for (const team of ["NORTH_SOUTH", "EAST_WEST"] as Team[]) {
    const [p1, p2] = teamMembers(team);
    const totalTricks = (state.tricksWon[p1] ?? 0) + (state.tricksWon[p2] ?? 0);
    if (state.roundNumber === 1 && totalTricks === 13) bostonTeam = team;

    let contractBid = 0, regularWon = totalTricks, nilBonus = 0;
    let nilMade: boolean | null = null;
    for (const p of [p1, p2]) {
      const b = state.bids[p] ?? { kind: "REGULAR", tricks: 1 };
      const pw = state.tricksWon[p] ?? 0;
      if (b.kind === "NIL" || b.kind === "BLIND_NIL") {
        const val = b.kind === "BLIND_NIL" ? 200 : 100;
        const made = pw === 0;
        nilMade = nilMade === null ? made : (nilMade && made);
        nilBonus += made ? val : -val;
        if (!made) regularWon -= pw;
      } else {
        contractBid += b.tricks;
      }
    }

    let contractPts = 0, bagPts = 0, bagPenalty = 0;
    let newBags = cumulativeBags[team] ?? 0;
    if (contractBid > 0) {
      if (regularWon >= contractBid) {
        contractPts = contractBid * 10;
        bagPts = regularWon - contractBid;
        newBags += bagPts;
      } else {
        contractPts = -contractBid * 10;
      }
    }
    if (newBags >= 10) {
      bagPenalty = -100 * Math.floor(newBags / 10);
      newBags %= 10;
    }
    const roundTotal = contractPts + bagPts + bagPenalty + nilBonus;
    teamScores[team] = (teamScores[team] ?? 0) + roundTotal;
    cumulativeBags[team] = newBags;
    summary[team] = {
      team, contractBid, regularTricksWon: regularWon, nilMade,
      nilBonusOrPenalty: nilBonus, contractPoints: contractPts,
      bagPoints: bagPts, bagPenalty, roundTotal,
      newTotalScore: teamScores[team], newCumulativeBags: newBags
    };
  }

  let winningTeam: Team | null = null;
  if (bostonTeam) {
    winningTeam = bostonTeam;
  } else {
    const ns = teamScores.NORTH_SOUTH;
    const ew = teamScores.EAST_WEST;
    if (ns >= target || ew >= target || ns <= negTarget || ew <= negTarget) {
      if (ns !== ew) winningTeam = ns > ew ? "NORTH_SOUTH" : "EAST_WEST";
    }
  }

  return {
    ...state,
    phase: winningTeam ? "GAME_OVER" : "ROUND_ENDED",
    teamScores,
    cumulativeBags,
    roundSummary: summary,
    winningTeam,
    isFirstHandBoston: bostonTeam !== null
  };
}

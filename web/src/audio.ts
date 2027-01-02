import type { Card, JokerMode, PlayerPosition, Trick } from "./types";
import { isSpade, seatTeam, trumpStrength } from "./types";

const FEMALE_NAMES = new Set([
  "latoya", "brenda", "ruth", "claudia", "cynthia", "denise", "lucy",
  "felicia", "gloria", "jocelyn", "nancy", "miranda", "monica", "nadine",
  "rhonda", "simone", "teresa", "valerie", "vanessa", "rosa", "yvonne"
]);

export type TableTalkCategory = "FIRST_SPADE_CUT" | "OVER_CUT_SPADE" | "BEAT_AN_ACE";

export interface TableTalkEvent {
  category: TableTalkCategory;
  speaker: PlayerPosition;
  line: string;
}

const VOICE_LINES: Record<TableTalkCategory, { line: string; id: string }[]> = {
  FIRST_SPADE_CUT: [
    { line: "Hmmm!", id: "bite_cut_1" },
    { line: "what you thought!", id: "bite_cut_2" },
    { line: "Don't worry about it.", id: "bite_cut_3" },
    { line: "Did you see that coming?!", id: "bite_cut_4" },
    { line: "Yeah, boy!", id: "bite_cut_5" }
  ],
  OVER_CUT_SPADE: [
    { line: "Not this time!", id: "bite_over_1" },
    { line: "Ha! And you just lost one!", id: "bite_over_2" },
    { line: "Not today!", id: "bite_over_3" },
    { line: "Eat my shorts!", id: "bite_over_4" },
    { line: "Yo, calm down, homie.", id: "bite_over_5" },
    { line: "I got you partner!", id: "bite_over_6" }
  ],
  BEAT_AN_ACE: [
    { line: "I hope you didn't count that.", id: "bite_ace_1" },
    { line: "You got another book?", id: "bite_ace_2" },
    { line: "Hope many ya'll bidded for again?", id: "bite_ace_3" },
    { line: "Please tell me ya'll got a plan?", id: "bite_ace_4" }
  ]
};

function currentWinningPlay(trick: Trick, jokerMode: JokerMode) {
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

export function detectTableTalk(
  prevTrick: Trick,
  newTrick: Trick,
  playedCard: Card,
  player: PlayerPosition,
  jokerMode: JokerMode,
  isCutthroat: boolean
): TableTalkEvent | null {
  if (prevTrick.plays.length === 0 || newTrick.plays.length === 0) return null;
  const leadCard = prevTrick.plays[0].card;
  const prevWinner = currentWinningPlay(prevTrick, jokerMode);
  const newWinner = currentWinningPlay(newTrick, jokerMode);
  const prevPlay = prevTrick.plays[prevTrick.plays.length - 1];
  const isOpponent = isCutthroat ? prevPlay.player !== player : seatTeam(prevPlay.player) !== seatTeam(player);

  let category: TableTalkCategory | null = null;
  if (
    !isSpade(leadCard) &&
    isSpade(prevPlay.card) &&
    isSpade(playedCard) &&
    isOpponent &&
    newWinner.player === player &&
    trumpStrength(playedCard, jokerMode) > trumpStrength(prevPlay.card, jokerMode)
  ) {
    category = "OVER_CUT_SPADE";
  } else if (prevWinner.card.rank === "ACE" && newWinner.player === player) {
    category = "BEAT_AN_ACE";
  } else if (
    !isSpade(leadCard) &&
    prevTrick.plays.every((p) => !isSpade(p.card)) &&
    isSpade(playedCard)
  ) {
    category = "FIRST_SPADE_CUT";
  }
  if (!category) return null;
  const opts = VOICE_LINES[category];
  const picked = opts[Math.floor(Math.random() * opts.length)];
  return { category, speaker: player, line: picked.line };
}

export class SoundManager {
  muted = false;
  private unlocked = false;
  private cache = new Map<string, HTMLAudioElement>();
  private lastVoice: HTMLAudioElement | null = null;

  unlock(): void {
    if (this.unlocked) return;
    this.unlocked = true;
    // Pre-create lightweight audio element on user gesture for iOS Safari
    const a = new Audio("/play/audio/card_slide.m4a");
    a.volume = 0;
    a.play().catch(() => {});
  }

  private getAudio(name: string): HTMLAudioElement {
    let el = this.cache.get(name);
    if (!el) {
      el = new Audio(`/play/audio/${name}.m4a`);
      el.preload = "auto";
      this.cache.set(name, el);
    }
    return el;
  }

  private playSfx(name: string, volume = 0.7): void {
    if (this.muted) return;
    try {
      const a = this.getAudio(name).cloneNode() as HTMLAudioElement;
      a.volume = volume;
      a.play().catch(() => {});
    } catch {
      // ignore autoplay block
    }
  }

  playCard(): void {
    const n = 1 + Math.floor(Math.random() * 5);
    this.playSfx(`playcard${n}`, 0.7);
  }

  playShuffle(): void {
    this.playSfx("card_shuffle", 0.65);
  }

  playSlide(): void {
    this.playSfx("card_slide", 0.65);
  }

  playSpadesBroken(): void {
    this.playSfx("spades_broken", 0.8);
  }

  playTrickClear(): void {
    this.playSfx("trick_clear", 0.65);
  }

  playVoiceBite(line: string, speakerName: string): void {
    if (this.muted) return;
    const all = [
      ...VOICE_LINES.FIRST_SPADE_CUT,
      ...VOICE_LINES.OVER_CUT_SPADE,
      ...VOICE_LINES.BEAT_AN_ACE
    ];
    const match = all.find((x) => x.line === line);
    if (!match) return;
    const cleanName = speakerName.replace(/\s*\(bot\)\s*$/i, "").trim().toLowerCase();
    const suffix = FEMALE_NAMES.has(cleanName) ? "f" : "m";
    try {
      if (this.lastVoice) {
        this.lastVoice.pause();
        this.lastVoice.currentTime = 0;
      }
      const a = this.getAudio(`${match.id}_${suffix}`);
      a.currentTime = 0;
      a.volume = 0.9;
      this.lastVoice = a;
      a.play().catch(() => {});
    } catch {
      // ignore
    }
  }
}

/**
 * "Stau-Tipp": every member of a jam group guesses in how many minutes the jam is over.
 * When the group's jam ends, the closest guess wins (ties: the earlier guess).
 */
export const MIN_BET_MINUTES = 1;
export const MAX_BET_MINUTES = 600;

export interface JamBet {
  userId: string;
  username: string;
  minutes: number;
  createdAt: Date;
}

export interface BetResult {
  winner: JamBet;
  /** Minutes from the winner's guess until the jam ended. */
  actualMinutes: number;
}

export function isValidBet(minutes: unknown): minutes is number {
  return typeof minutes === "number" && Number.isInteger(minutes) && minutes >= MIN_BET_MINUTES && minutes <= MAX_BET_MINUTES;
}

export function resolveBets(bets: JamBet[], endedAt: Date): BetResult | null {
  let best: { bet: JamBet; difference: number; actual: number } | null = null;
  for (const bet of bets) {
    const actual = Math.max(0, Math.round((endedAt.getTime() - bet.createdAt.getTime()) / 60_000));
    const difference = Math.abs(bet.minutes - actual);
    if (!best || difference < best.difference ||
      (difference === best.difference && bet.createdAt < best.bet.createdAt)) {
      best = { bet, difference, actual };
    }
  }
  return best ? { winner: best.bet, actualMinutes: best.actual } : null;
}

import type { PageDTO } from "../dtos/PageDTO";
import type { WalletBalanceDTO, WalletMovementDTO } from "../dtos/WalletDTO";
import { apiJson } from "./api-client";

export function getWalletBalance(signal: AbortSignal) {
  return apiJson<WalletBalanceDTO>("/api/v1/wallets/me", { signal });
}

export function getWalletMovements(page: number, signal: AbortSignal) {
  return apiJson<PageDTO<WalletMovementDTO>>(`/api/v1/wallets/me/movements?page=${page}&size=10`, { signal });
}

export function formatBalance(value: number) {
  return new Intl.NumberFormat("en-US", { style: "currency", currency: "EUR" }).format(value);
}

export const movementLabels: Record<WalletMovementDTO["type"], string> = {
  OPENING: "Opening balance",
  TEST_CREDIT: "Test credit",
  DEPOSIT: "Deposit",
  BET_STAKE: "Bet stake",
  BET_PAYOUT: "Bet payout",
  WITHDRAWAL: "Withdrawal",
  REVERSAL: "Reversal",
};

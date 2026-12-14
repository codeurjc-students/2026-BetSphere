export type WalletMovementDTO = {
  id: number;
  type: "OPENING" | "TEST_CREDIT" | "DEPOSIT" | "BET_STAKE" | "BET_PAYOUT" | "WITHDRAWAL" | "REVERSAL";
  amount: number;
  reference: string;
  createdAt: string;
  reversedMovementId: number | null;
};

export type WalletBalanceDTO = { balance: number };

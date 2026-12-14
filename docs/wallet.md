# Virtual wallet (P4-06 · #151)

The balance stays on `User.virtualBalance`. Java uses `BigDecimal` and MySQL uses
`DECIMAL(19,2)`. The existing account DTO still returns a JSON number, so profile
and visited-match history continue to display the balance without client arithmetic.
All new balance changes go through `WalletService`; profile updates cannot set it.
`WalletMapper` maps request DTOs to entities and response entities to DTOs in the
controller, following the other catalogue controllers. Services do not construct DTOs.

`WalletMovement` stores the signed amount, type, server timestamp, reference and
the original movement ID for a reversal. Positive amounts credit the account;
negative amounts debit it. Types distinguish opening balances, test credits,
deposits, stakes, payouts, withdrawals and reversals. Existing entries are not edited.
Account deletion also removes its movements, following the existing account deletion behavior.

## Code and transactions

`WalletService.credit`, `debit` and `reverse` lock the user row, check a reference,
validate the resulting balance and save the movement in the same transaction.
Concurrent operations for one account run in sequence. A repeat with identical
parameters returns the saved movement; conflicting reuse returns an error.
References are unique per user, using the existing database string comparison, and accept 1–100 ASCII letters,
digits, colons, underscores or hyphens. Callers must reuse a stable reference,
such as `stripe:payment-id` or `bet:bet-id`, for retries.

A reversal creates an opposite entry and can happen once per original movement.
Reversals cannot target opening balances or other reversals. Reversing a credit
requires enough remaining balance; this issue does not introduce debt balances.
Amounts must be positive, fit the decimal column and have at most two decimal places.
The sign comes from the operation, never from client input.

Future betting and Stripe services call this service inside their own transaction.
A failure rolls back both their database changes and the wallet changes. Stripe
confirmation verification and betting rules belong to their respective issues.

## User interface

My Profile reads the current balance from the wallet API. History displays the
current balance and paginated wallet movements, with signed amounts, movement
types, dates and references. Reversals identify the original movement.
Navigation keeps the selected page in walletPage in the URL. React Router loaders
load the data, cancel old requests and allow refresh or retry; no wallet data is
kept in local component state. An unavailable balance is not replaced with a cached
value. Recently viewed matches and the betting activity placeholder remain available.

![Wallet history on desktop](images/v0.2/wallet-desktop.png)

![Wallet history on mobile](images/v0.2/wallet-mobile.png)

## API

- `GET /api/v1/wallets/me`: `{ "balance": 100.00 }` for the authenticated account.
- `GET /api/v1/wallets/me/movements?page=0&size=10`: Spring Page of movement DTOs,
  newest ID first. Size is 1–100. The account comes from authentication, not a request ID.
- `POST /api/v1/wallets/{userId}/test-credits`: admin and CSRF required.
  Body: `{ "amount": 100.00, "reference": "demo:wallet-1" }`.
  Returns a movement DTO. Enable explicitly with
  `betsphere.wallet.test-credits-enabled=true` only in the demo/test environment.
  Disabled by default (404). Reusing the body is safe; another reference adds another credit.

Invalid amounts, references or insufficient balance return 400; conflicting
references return 409; missing users return 404. There are no public debit or
generic credit endpoints. The existing JWT and CSRF mechanisms apply.

## Existing accounts

The existing Hibernate schema update creates the movement table and changes the
balance column to DECIMAL. No SQL file or manual migration is required.
At startup, WalletService initializes accounts without movements: NULL becomes
zero and the converted balance is recorded once as an OPENING movement.
Repeating initialization does not duplicate entries. New accounts start at zero.

The conversion rounds to two decimal places. For example, an existing 12.345
becomes 12.35. WalletUpgradeIntegrationTest starts with the former DOUBLE column
and verifies Hibernate's update, preserved balances and repeated initialization.
The Java initialization rejects negative or out-of-range existing balances.

Fund demo accounts through the opt-in admin endpoint with a stable reference.
No automatic credits are granted at registration or startup.

import { useState } from "react";
import { Link, useNavigation, useRevalidator, useSearchParams } from "react-router";
import type { Route } from "./+types/history";
import { requireUser } from "../services/auth-guards";
import { formatDateTime } from "../services/format-date";
import { getRecentMatches } from "../services/recent-matches";
import { formatBalance, getWalletBalance, getWalletMovements, movementLabels } from "../services/wallet-service";

export async function clientLoader(args: Route.ClientLoaderArgs) {
  const user = await requireUser(args);
  const page = Number(new URL(args.request.url).searchParams.get("walletPage") ?? "0");
  if (!Number.isSafeInteger(page) || page < 0) throw new Response("Invalid wallet page.", { status: 400 });
  const [balance, movements] = await Promise.allSettled([
    getWalletBalance(args.request.signal), getWalletMovements(page, args.request.signal),
  ]);
  if (args.request.signal.aborted) throw args.request.signal.reason;
  await requireUser(args);
  return {
    user, page,
    balance: balance.status === "fulfilled" ? balance.value.balance : null,
    movements: movements.status === "fulfilled" ? movements.value : null,
  };
}

function RecentlyViewed({ userId }: { userId: number }) {
  const [matches] = useState(() => getRecentMatches(userId));

  return (
    <section className="history-views" aria-labelledby="recent-matches-heading">
      <div className="history-section-top">
        <div>
          <h2 id="recent-matches-heading">Recently viewed matches</h2>
          <p>Matches you opened on this browser while signed in.</p>
        </div>
        <Link className="text-link" to="/matches">Explore matches</Link>
      </div>
      {matches.length ? (
        <ul className="history-matches">
          {matches.map((match) => (
            <li key={match.id}>
              <Link to={`/match/${match.id}`}>
                <span><strong>{match.name}</strong><small>{match.competition}</small></span>
                <time dateTime={match.viewedAt}>{formatDateTime(match.viewedAt)}</time>
              </Link>
            </li>
          ))}
        </ul>
      ) : <p className="history-empty">Open a match to add it here.</p>}
    </section>
  );
}

export default function HistoryPage({ loaderData: { user, balance, movements, page } }: Route.ComponentProps) {
  const revalidator = useRevalidator();
  const navigation = useNavigation();
  const [search] = useSearchParams();
  const busy = revalidator.state !== "idle" || navigation.state !== "idle";
  const pageLink = (target: number) => {
    const query = new URLSearchParams(search);
    query.set("walletPage", String(target));
    return `/history?${query}#wallet`;
  };
  return (
    <main className="container-xl arena-page account-page history-page">
      <header className="arena-hero account-hero history-heading">
        <div>
          <h1 className="page-title">History</h1>
          <p>Account activity for {user.username}</p>
        </div>
        <Link to="/profile" className="text-link">My Profile</Link>
      </header>
      <div className="history-layout" aria-busy={busy}>
        <section className="balance-panel">
          <h2>Current virtual balance</h2>
          {balance === null ? <p role="alert">Could not load your balance.</p> : <strong>{formatBalance(balance)}</strong>}
          <p>Virtual credits for your BetSphere activity.</p>
        </section>
        <section className="history-ledger" id="wallet" aria-labelledby="wallet-heading">
          <div className="history-section-top">
            <div><h2 id="wallet-heading">Wallet movements</h2><p>Credits and debits, newest first.</p></div>
            <button type="button" className="btn btn-outline-light" disabled={busy}
              onClick={() => void revalidator.revalidate()}>{balance === null || movements === null ? "Retry wallet" : "Refresh wallet"}</button>
          </div>
          {busy && <p role="status">Loading wallet…</p>}
          {movements === null ? <p className="history-empty" role="alert">Could not load your movements. Please try again.</p>
            : <>
              {movements.content.length === 0 ? <div className="history-empty">
                <strong>{page === 0 ? "No wallet movements yet" : "No movements on this page"}</strong>
                <p>{page === 0 ? "Your credits and debits will appear here." : "Return to the latest movements to continue."}</p>
                {page > 0 && <Link to={pageLink(0)}>Latest movements</Link>}
              </div> : <ol className="wallet-movements">
                {movements.content.map(movement => <li key={movement.id}>
                  <div className="wallet-movement-top">
                    <strong>{movementLabels[movement.type] ?? "Wallet movement"}</strong>
                    <span className="wallet-amount">{movement.amount > 0 ? "+" : ""}{formatBalance(movement.amount)}</span>
                  </div>
                  <time dateTime={movement.createdAt}>{formatDateTime(movement.createdAt)}</time>
                  <small>Reference: {movement.reference}</small>
                  {movement.reversedMovementId !== null && <small>Reverses movement #{movement.reversedMovementId}</small>}
                </li>)}
              </ol>}
              {(movements.totalPages > 1 || page > 0) && <nav className="wallet-pagination" aria-label="Wallet pages">
                {page > 0 && <Link className="text-link" to={pageLink(page - 1)}>Newer movements</Link>}
                <span>Page {page + 1}{movements.totalPages > 0 && ` of ${movements.totalPages}`}</span>
                {!movements.last && <Link className="text-link" to={pageLink(page + 1)}>Older movements</Link>}
              </nav>}
            </>}
        </section>
        <section className="history-ledger" aria-labelledby="ledger-heading">
          <h2 id="ledger-heading">Betting activity</h2>
          <div className="history-empty">
            <strong>No activity to display yet</strong>
            <p>Virtual bets and their results will appear here when betting is available.</p>
          </div>
        </section>
        <RecentlyViewed key={user.id} userId={user.id} />
      </div>
    </main>
  );
}

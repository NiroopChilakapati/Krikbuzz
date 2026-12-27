import { useCallback, useEffect, useMemo, useState } from "react";
import { apiRequest } from "./api/client";
import { useMatchSocket } from "./hooks/useMatchSocket";

const MATCH_KEY = "demo";

const AUS_BATTERS = new Set([
  "Travis Head",
  "Mitchell Marsh",
  "Steve Smith",
  "Marnus Labuschagne",
  "Josh Inglis",
  "Glenn Maxwell",
  "Marcus Stoinis",
  "Pat Cummins",
  "Mitchell Starc",
  "Adam Zampa",
  "Josh Hazlewood",
]);

function getBallInnings(b) {
  return b.inningsNumber || (AUS_BATTERS.has(b.batter) ? 2 : 1);
}

function ballBadge(ball) {
  if (ball.wicket) return { label: "W", cls: "wicket" };
  if (!ball.legalDelivery) return { label: `${ball.totalRuns}wd`, cls: "" };
  if (ball.runsOffBat === 6) return { label: "6", cls: "six" };
  if (ball.runsOffBat === 4) return { label: "4", cls: "four" };
  return { label: String(ball.totalRuns), cls: "" };
}

export default function App() {
  const [match, setMatch] = useState(null);
  const [balls, setBalls] = useState([]);
  const [chat, setChat] = useState([]);
  const [leaderboard, setLeaderboard] = useState([]);
  const [inningsSummary, setInningsSummary] = useState(null);
  const [activeTab, setActiveTab] = useState("scorecard"); // scorecard | feed | predict | chat | ask
  const [selectedInnings, setSelectedInnings] = useState(1);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState("");

  // Auth state
  const [token, setToken] = useState(
    () => localStorage.getItem("kb_token") || "",
  );
  const [user, setUser] = useState(() => {
    const raw = localStorage.getItem("kb_user");
    return raw ? JSON.parse(raw) : null;
  });
  const [authModalOpen, setAuthModalOpen] = useState(false);
  const [authMode, setAuthMode] = useState("login");
  const [authForm, setAuthForm] = useState({
    name: "",
    email: "",
    password: "",
  });
  const [authError, setAuthError] = useState("");

  // Prediction state
  const [selectedBucket, setSelectedBucket] = useState("6-10");
  const [predMsg, setPredMsg] = useState(null);

  // Chat state
  const [chatInput, setChatInput] = useState("");
  const [chatError, setChatError] = useState("");
  const [chatSending, setChatSending] = useState(false);

  // Ask state
  const [askInput, setAskInput] = useState("");
  const [askAnswer, setAskAnswer] = useState("");
  const [askError, setAskError] = useState("");
  const [askLoading, setAskLoading] = useState(false);

  function openLoginModal() {
    setAuthMode("login");
    setAuthError("");
    setAuthModalOpen(true);
  }

  // Initial load
  useEffect(() => {
    let active = true;
    async function loadInitial() {
      setLoading(true);
      setLoadError("");
      try {
        const [matchesData, chatData, lbData] = await Promise.all([
          apiRequest("/api/matches"),
          apiRequest(`/api/matches/${MATCH_KEY}/chat`).catch(() => []),
          apiRequest(`/api/matches/${MATCH_KEY}/leaderboard`).catch(() => []),
        ]);
        if (!active) return;
        const demoMatch = Array.isArray(matchesData)
          ? matchesData.find((m) => m.matchKey === MATCH_KEY) || matchesData[0]
          : null;
        setMatch(demoMatch);
        setChat(Array.isArray(chatData) ? chatData : []);
        setLeaderboard(Array.isArray(lbData) ? lbData : []);
      } catch (err) {
        if (active) setLoadError(err.message);
      } finally {
        if (active) setLoading(false);
      }
    }
    loadInitial();
    return () => {
      active = false;
    };
  }, []);

  const refreshLeaderboard = useCallback(async () => {
    try {
      const lb = await apiRequest(`/api/matches/${MATCH_KEY}/leaderboard`);
      setLeaderboard(Array.isArray(lb) ? lb : []);
    } catch {
      // ignore transient errors
    }
  }, []);

  // WebSocket live updates + reconnect replay
  const handleBall = useCallback(
    (incoming) => {
      setBalls((prev) => {
        if (prev.some((b) => b.seq === incoming.seq)) return prev;
        const next = [...prev, incoming].sort((a, b) => a.seq - b.seq);
        return next;
      });
      if (getBallInnings(incoming) === 2) {
        setSelectedInnings(2);
      }
      if (incoming.legalDelivery && incoming.ballNumber === 6) {
        refreshLeaderboard();
      }
    },
    [refreshLeaderboard],
  );

  const handleCommentary = useCallback((seq, commentary) => {
    setBalls((prev) =>
      prev.map((b) => (b.seq === seq ? { ...b, commentary } : b)),
    );
  }, []);

  const handleChat = useCallback((msg) => {
    setChat((prev) =>
      prev.some((c) => c.id === msg.id) ? prev : [...prev, msg],
    );
  }, []);

  const { status: wsStatus } = useMatchSocket(MATCH_KEY, {
    onBall: handleBall,
    onCommentary: handleCommentary,
    onChat: handleChat,
    onInningsSummary: setInningsSummary,
  });

  // Compute live scoreboard for both innings + active chase status
  const scoreboard = useMemo(() => {
    const inn1 = { runs: 0, wickets: 0, legalBalls: 0 };
    const inn2 = { runs: 0, wickets: 0, legalBalls: 0 };
    let activeInnings = 1;

    for (const b of balls) {
      const inn = getBallInnings(b);
      if (inn === 2) activeInnings = 2;
      const targetObj = inn === 1 ? inn1 : inn2;
      targetObj.runs += b.totalRuns || 0;
      if (b.wicket) targetObj.wickets += 1;
      if (b.legalDelivery) targetObj.legalBalls += 1;
    }

    const current = activeInnings === 1 ? inn1 : inn2;
    const completedOvers = Math.floor(current.legalBalls / 6);
    const ballsInOver = current.legalBalls % 6;
    const crr =
      current.legalBalls === 0
        ? "0.00"
        : ((current.runs * 6) / current.legalBalls).toFixed(2);
    const nextOver =
      ballsInOver === 0 ? completedOvers + 1 : completedOvers + 2;

    const target = activeInnings === 2 ? inn1.runs + 1 : null;
    let statusText = "";
    if (activeInnings === 2) {
      const runsNeeded = target - inn2.runs;
      const ballsLeft = Math.max(0, 120 - inn2.legalBalls);
      if (runsNeeded <= 0) {
        statusText = `Australia won by ${10 - inn2.wickets} wickets`;
      } else if (inn2.wickets >= 10 || ballsLeft === 0) {
        statusText =
          inn2.runs === inn1.runs
            ? "Match tied"
            : `India won by ${inn1.runs - inn2.runs} runs`;
      } else {
        statusText = `Target ${target} · Australia need ${runsNeeded} runs in ${ballsLeft} balls`;
      }
    }

    return {
      activeInnings,
      battingTeam: activeInnings === 1 ? "India" : "Australia",
      inn1,
      inn2,
      runs: current.runs,
      wickets: current.wickets,
      overs: `${completedOvers}.${ballsInOver}`,
      crr,
      nextOver,
      statusText,
      recent: balls.slice(-12),
    };
  }, [balls]);

  // Compute live batting & bowling scorecard for the selected innings
  const scorecard = useMemo(() => {
    const battersMap = new Map();
    const bowlersMap = new Map();
    let extrasTotal = 0;

    const inningsBalls = balls.filter(
      (b) => getBallInnings(b) === selectedInnings,
    );

    for (const b of inningsBalls) {
      extrasTotal += b.extras || 0;

      if (b.batter) {
        if (!battersMap.has(b.batter)) {
          battersMap.set(b.batter, {
            name: b.batter,
            runs: 0,
            balls: 0,
            fours: 0,
            sixes: 0,
            out: false,
            dismissal: "not out",
          });
        }
        const bat = battersMap.get(b.batter);
        bat.runs += b.runsOffBat || 0;
        if (b.legalDelivery) bat.balls += 1;
        if (b.runsOffBat === 4) bat.fours += 1;
        if (b.runsOffBat === 6) bat.sixes += 1;
        if (b.wicket) {
          bat.out = true;
          bat.dismissal = `${(b.wicketType || "out").toLowerCase()} b ${b.bowler}`;
        }
      }

      if (b.bowler) {
        if (!bowlersMap.has(b.bowler)) {
          bowlersMap.set(b.bowler, {
            name: b.bowler,
            legalBalls: 0,
            runs: 0,
            wickets: 0,
          });
        }
        const bowl = bowlersMap.get(b.bowler);
        bowl.runs += b.totalRuns || 0;
        if (b.legalDelivery) bowl.legalBalls += 1;
        if (b.wicket) bowl.wickets += 1;
      }
    }

    const batting = Array.from(battersMap.values()).map((bat) => ({
      ...bat,
      sr: bat.balls === 0 ? "0.00" : ((bat.runs * 100) / bat.balls).toFixed(2),
    }));

    const bowling = Array.from(bowlersMap.values()).map((bowl) => {
      const ov = `${Math.floor(bowl.legalBalls / 6)}.${bowl.legalBalls % 6}`;
      const econ =
        bowl.legalBalls === 0
          ? "0.00"
          : ((bowl.runs * 6) / bowl.legalBalls).toFixed(2);
      return { ...bowl, overs: ov, econ };
    });

    return { batting, bowling, extrasTotal };
  }, [balls, selectedInnings]);

  // Handlers
  async function handleAuthSubmit(e) {
    e.preventDefault();
    setAuthError("");
    try {
      const path =
        authMode === "signup" ? "/api/auth/signup" : "/api/auth/login";
      const payload =
        authMode === "signup"
          ? authForm
          : { email: authForm.email, password: authForm.password };
      const res = await apiRequest(path, { method: "POST", body: payload });
      setToken(res.token);
      setUser(res.user);
      localStorage.setItem("kb_token", res.token);
      localStorage.setItem("kb_user", JSON.stringify(res.user));
      setAuthModalOpen(false);
      setAuthForm({ name: "", email: "", password: "" });
    } catch (err) {
      setAuthError(err.message);
    }
  }

  function handleLogout() {
    setToken("");
    setUser(null);
    localStorage.removeItem("kb_token");
    localStorage.removeItem("kb_user");
  }

  async function handlePredictionSubmit(e) {
    e.preventDefault();
    if (!token) {
      openLoginModal();
      return;
    }
    setPredMsg(null);
    try {
      await apiRequest(`/api/matches/${MATCH_KEY}/predictions`, {
        method: "POST",
        token,
        body: {
          innings: scoreboard.activeInnings,
          over: scoreboard.nextOver,
          bucket: selectedBucket,
        },
      });
      setPredMsg({
        type: "success",
        text: `Locked in ${selectedBucket} runs for Over ${scoreboard.nextOver}.`,
      });
      refreshLeaderboard();
    } catch (err) {
      setPredMsg({ type: "error", text: err.message });
    }
  }

  async function handleChatSubmit(e) {
    e.preventDefault();
    if (!token) {
      openLoginModal();
      return;
    }
    if (!chatInput.trim()) return;
    setChatError("");
    setChatSending(true);
    try {
      await apiRequest(`/api/matches/${MATCH_KEY}/chat`, {
        method: "POST",
        token,
        body: { text: chatInput.trim() },
      });
      setChatInput("");
    } catch (err) {
      setChatError(err.message);
    } finally {
      setChatSending(false);
    }
  }

  async function handleAskSubmit(e) {
    e.preventDefault();
    if (!token) {
      openLoginModal();
      return;
    }
    if (!askInput.trim()) return;
    setAskError("");
    setAskLoading(true);
    try {
      const res = await apiRequest(`/api/matches/${MATCH_KEY}/ask`, {
        method: "POST",
        token,
        body: { question: askInput.trim() },
      });
      setAskAnswer(res.answer);
    } catch (err) {
      setAskError(err.message);
    } finally {
      setAskLoading(false);
    }
  }

  return (
    <>
      <header className="topbar">
        <div className="topbar-inner">
          <div className="brand">
            <span className="brand-mark">LIVE</span>
            <span>Krikbuzz Live</span>
          </div>
          <div className="topbar-right">
            <span className="conn-pill" role="status" aria-live="polite">
              <span
                className={`conn-dot ${wsStatus === "live" ? "live" : ""}`}
              />
              {wsStatus === "live" ? "Connected" : "Syncing..."}
            </span>
            {user ? (
              <button className="btn btn-dark" onClick={handleLogout}>
                {user.name} · Log out
              </button>
            ) : (
              <button className="btn btn-dark" onClick={openLoginModal}>
                Log in
              </button>
            )}
          </div>
        </div>
      </header>

      <main className="container">
        {loadError && <div className="alert alert-error">{loadError}</div>}

        {/* Scoreboard Card */}
        <section
          className="card"
          aria-label="Live Scoreboard"
          aria-live="polite"
        >
          <div className="card-body">
            <div className="match-meta">
              {match
                ? `${match.teamA} vs ${match.teamB} · ${match.venue || "Live Match Centre"}`
                : loading
                  ? "Loading match..."
                  : "Demo Match · Live"}
            </div>
            <div className="scoreboard-top">
              <div className="score-main tabular">
                <span className="score-runs">
                  {scoreboard.battingTeam} {scoreboard.runs}/
                  {scoreboard.wickets}
                </span>
                <span className="score-overs">({scoreboard.overs} ov)</span>
              </div>
              <div className="score-stats tabular">
                <span>
                  CRR <strong>{scoreboard.crr}</strong>
                </span>
                <span>
                  Balls <strong>{balls.length}</strong>
                </span>
              </div>
            </div>

            {scoreboard.statusText && (
              <div
                style={{
                  marginBottom: "14px",
                  fontSize: "0.9rem",
                  fontWeight: 700,
                  color: "var(--brand-mid)",
                }}
              >
                {scoreboard.statusText}
              </div>
            )}

            <div className="recent-strip" aria-label="Recent deliveries">
              <span className="recent-label">Recent</span>
              {scoreboard.recent.length === 0 ? (
                <span
                  style={{ fontSize: "0.82rem", color: "var(--text-muted)" }}
                >
                  Waiting for first delivery...
                </span>
              ) : (
                scoreboard.recent.map((b) => {
                  const badge = ballBadge(b);
                  return (
                    <span
                      key={b.seq}
                      className={`ball-chip tabular ${badge.cls}`}
                    >
                      {badge.label}
                    </span>
                  );
                })
              )}
            </div>
          </div>

          <nav className="tabs" role="tablist">
            {[
              ["scorecard", "Scorecard"],
              ["feed", "Commentary"],
              ["predict", "Predictions"],
              ["chat", "Fan Chat"],
              ["ask", "Ask Match"],
            ].map(([key, label]) => (
              <button
                key={key}
                role="tab"
                aria-selected={activeTab === key}
                className={`tab-btn ${activeTab === key ? "active" : ""}`}
                onClick={() => setActiveTab(key)}
              >
                {label}
              </button>
            ))}
          </nav>
        </section>

        {/* AI Innings Summary Banner */}
        {inningsSummary && (
          <section className="card" aria-label="Innings Summary">
            <div className="card-header">
              <h2 className="card-title">
                {inningsSummary.headline} · 3 Highlights
              </h2>
              <button className="btn" onClick={() => setInningsSummary(null)}>
                Dismiss
              </button>
            </div>
            <div className="card-body">
              <ul
                style={{
                  margin: 0,
                  paddingLeft: "18px",
                  display: "grid",
                  gap: "6px",
                }}
              >
                {inningsSummary.highlights?.map((item, i) => (
                  <li key={i}>{item}</li>
                ))}
              </ul>
            </div>
          </section>
        )}

        {/* Active Panel */}
        {activeTab === "feed" && (
          <section className="card" aria-label="Ball by ball commentary">
            <div className="card-header">
              <h2 className="card-title">Ball-by-Ball Commentary</h2>
            </div>
            {balls.length === 0 ? (
              <div className="empty-state">
                No deliveries yet. Start the simulator to see live commentary.
              </div>
            ) : (
              <ul className="feed-list">
                {[...balls].reverse().map((b) => {
                  const badge = ballBadge(b);
                  return (
                    <li key={b.seq} className="feed-item">
                      <div className="feed-over tabular">
                        {Math.max(0, b.overNumber - 1)}.{b.ballNumber}
                      </div>
                      <span className={`ball-chip tabular ${badge.cls}`}>
                        {badge.label}
                      </span>
                      <div>
                        <div className="feed-players">
                          {b.bowler} to {b.batter}
                        </div>
                        <div className="feed-commentary">{b.commentary}</div>
                      </div>
                    </li>
                  );
                })}
              </ul>
            )}
          </section>
        )}

        {activeTab === "scorecard" && (
          <div className="stack">
            <div style={{ display: "flex", gap: "10px" }}>
              <button
                className={`btn ${selectedInnings === 1 ? "btn-primary" : ""}`}
                onClick={() => setSelectedInnings(1)}
              >
                India ({scoreboard.inn1.runs}/{scoreboard.inn1.wickets})
              </button>
              <button
                className={`btn ${selectedInnings === 2 ? "btn-primary" : ""}`}
                onClick={() => setSelectedInnings(2)}
              >
                Australia ({scoreboard.inn2.runs}/{scoreboard.inn2.wickets})
              </button>
            </div>

            <section className="card" aria-label="Batting Scorecard">
              <div className="card-header">
                <h2 className="card-title">
                  {selectedInnings === 1 ? "India" : "Australia"} Batting
                </h2>
                <span
                  style={{ fontSize: "0.78rem", color: "var(--text-muted)" }}
                >
                  Extras: <strong>{scorecard.extrasTotal}</strong>
                </span>
              </div>
              {scorecard.batting.length === 0 ? (
                <div className="empty-state">No batting data yet.</div>
              ) : (
                <table className="table tabular">
                  <thead>
                    <tr>
                      <th>Batter</th>
                      <th>R</th>
                      <th>B</th>
                      <th>4s</th>
                      <th>6s</th>
                      <th>SR</th>
                    </tr>
                  </thead>
                  <tbody>
                    {scorecard.batting.map((bat) => (
                      <tr key={bat.name}>
                        <td>
                          <strong>{bat.name}</strong>
                          <div
                            style={{
                              fontSize: "0.76rem",
                              color: "var(--text-muted)",
                            }}
                          >
                            {bat.dismissal}
                          </div>
                        </td>
                        <td>
                          <strong>{bat.runs}</strong>
                        </td>
                        <td>{bat.balls}</td>
                        <td>{bat.fours}</td>
                        <td>{bat.sixes}</td>
                        <td>{bat.sr}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              )}
            </section>

            <section className="card" aria-label="Bowling Scorecard">
              <div className="card-header">
                <h2 className="card-title">
                  {selectedInnings === 1 ? "Australia" : "India"} Bowling
                </h2>
              </div>
              {scorecard.bowling.length === 0 ? (
                <div className="empty-state">No bowling data yet.</div>
              ) : (
                <table className="table tabular">
                  <thead>
                    <tr>
                      <th>Bowler</th>
                      <th>O</th>
                      <th>R</th>
                      <th>W</th>
                      <th>Econ</th>
                    </tr>
                  </thead>
                  <tbody>
                    {scorecard.bowling.map((bowl) => (
                      <tr key={bowl.name}>
                        <td>
                          <strong>{bowl.name}</strong>
                        </td>
                        <td>{bowl.overs}</td>
                        <td>{bowl.runs}</td>
                        <td>
                          <strong>{bowl.wickets}</strong>
                        </td>
                        <td>{bowl.econ}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              )}
            </section>
          </div>
        )}

        {activeTab === "predict" && (
          <div className="workspace">
            <section className="card">
              <div className="card-header">
                <h2 className="card-title">
                  Predict Over {scoreboard.nextOver}
                </h2>
              </div>
              <div className="card-body">
                <p
                  style={{
                    margin: "0 0 8px",
                    fontSize: "0.88rem",
                    color: "var(--text-muted)",
                  }}
                >
                  Pick the runs bucket for Over {scoreboard.nextOver}. Exact =
                  10 pts, adjacent = 3 pts.
                </p>
                {predMsg && (
                  <div
                    className={`alert ${predMsg.type === "error" ? "alert-error" : "alert-success"}`}
                  >
                    {predMsg.text}
                  </div>
                )}
                <form onSubmit={handlePredictionSubmit}>
                  <div className="bucket-grid">
                    {["0-5", "6-10", "11+"].map((bucket) => (
                      <button
                        type="button"
                        key={bucket}
                        className={`bucket-btn ${selectedBucket === bucket ? "selected" : ""}`}
                        onClick={() => setSelectedBucket(bucket)}
                      >
                        {bucket} runs
                      </button>
                    ))}
                  </div>
                  <button
                    type="submit"
                    className="btn btn-primary"
                    style={{ width: "100%" }}
                  >
                    Lock Prediction
                  </button>
                </form>
              </div>
            </section>

            <section className="card">
              <div className="card-header">
                <h2 className="card-title">Leaderboard</h2>
              </div>
              {leaderboard.length === 0 ? (
                <div className="empty-state">No predictions scored yet.</div>
              ) : (
                <table className="table tabular">
                  <thead>
                    <tr>
                      <th>#</th>
                      <th>Fan</th>
                      <th>Points</th>
                    </tr>
                  </thead>
                  <tbody>
                    {leaderboard.map((row, idx) => (
                      <tr key={row.userId}>
                        <td>{idx + 1}</td>
                        <td>{row.name}</td>
                        <td>
                          <strong>{row.totalPoints}</strong>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              )}
            </section>
          </div>
        )}

        {activeTab === "chat" && (
          <section className="card">
            <div className="card-header">
              <h2 className="card-title">Live Fan Chat</h2>
              <span style={{ fontSize: "0.75rem", color: "var(--text-muted)" }}>
                AI Moderated · 5 msgs / 10s
              </span>
            </div>
            <div className="card-body">
              {chatError && (
                <div className="alert alert-error">{chatError}</div>
              )}
              <div className="chat-log" aria-live="polite">
                {chat.length === 0 ? (
                  <div className="empty-state">
                    Be the first fan to say something.
                  </div>
                ) : (
                  chat.map((m) => (
                    <div key={m.id} className="chat-msg">
                      <span className="chat-sender">{m.senderName}</span>
                      <span>{m.text}</span>
                    </div>
                  ))
                )}
              </div>
              <form className="form-row" onSubmit={handleChatSubmit}>
                <input
                  className="input"
                  placeholder={
                    user ? "Write a message..." : "Log in to join fan chat"
                  }
                  value={chatInput}
                  onChange={(e) => setChatInput(e.target.value)}
                  maxLength={500}
                />
                <button className="btn btn-primary" disabled={chatSending}>
                  Send
                </button>
              </form>
            </div>
          </section>
        )}

        {activeTab === "ask" && (
          <section className="card">
            <div className="card-header">
              <h2 className="card-title">Ask the Match</h2>
            </div>
            <div className="card-body stack">
              <p
                style={{
                  margin: 0,
                  fontSize: "0.88rem",
                  color: "var(--text-muted)",
                }}
              >
                Ask anything about live stats (e.g., "Who is the top scorer?" or
                "How many sixes so far?").
              </p>
              {askError && <div className="alert alert-error">{askError}</div>}
              <form className="form-row" onSubmit={handleAskSubmit}>
                <input
                  className="input"
                  placeholder="Ask a question about this match..."
                  value={askInput}
                  onChange={(e) => setAskInput(e.target.value)}
                  maxLength={300}
                />
                <button className="btn btn-primary" disabled={askLoading}>
                  {askLoading ? "Asking..." : "Ask"}
                </button>
              </form>
              {askAnswer && (
                <div className="chat-msg" style={{ whiteSpace: "pre-line" }}>
                  {askAnswer}
                </div>
              )}
            </div>
          </section>
        )}
      </main>

      {/* Auth Modal */}
      {authModalOpen && (
        <div className="modal-backdrop" onClick={() => setAuthModalOpen(false)}>
          <div className="modal-card" onClick={(e) => e.stopPropagation()}>
            <h3 style={{ margin: "0 0 12px" }}>
              {authMode === "login"
                ? "Log in to Krikbuzz Live"
                : "Create Fan Account"}
            </h3>
            {authError && <div className="alert alert-error">{authError}</div>}
            <form className="stack" onSubmit={handleAuthSubmit}>
              {authMode === "signup" && (
                <input
                  className="input"
                  placeholder="Full name"
                  value={authForm.name}
                  onChange={(e) =>
                    setAuthForm({ ...authForm, name: e.target.value })
                  }
                  required
                />
              )}
              <input
                className="input"
                type="email"
                placeholder="Email"
                value={authForm.email}
                onChange={(e) =>
                  setAuthForm({ ...authForm, email: e.target.value })
                }
                required
              />
              <input
                className="input"
                type="password"
                placeholder="Password"
                value={authForm.password}
                onChange={(e) =>
                  setAuthForm({ ...authForm, password: e.target.value })
                }
                required
              />
              <button type="submit" className="btn btn-primary">
                {authMode === "login" ? "Log in" : "Sign up"}
              </button>
              <button
                type="button"
                className="btn"
                onClick={() =>
                  setAuthMode(authMode === "login" ? "signup" : "login")
                }
              >
                {authMode === "login"
                  ? "Need an account? Sign up"
                  : "Already have an account? Log in"}
              </button>
            </form>
          </div>
        </div>
      )}
    </>
  );
}

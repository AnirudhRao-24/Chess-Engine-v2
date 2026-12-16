<div align="center">
  <img src="assets/logo.png" alt="Chess v2 Logo" width="140" />
  <h1>Chess v2</h1>
  <p><strong>A fast, zero-allocation Java UCI chess engine — rated ~2,647 CCRL Blitz Elo (+401 Elo over initial v2 / +1,180 over v1).</strong></p>
  <p>
    <img src="https://img.shields.io/badge/Language-Java%2017%2B-orange?style=flat-square" alt="Language" />
    <img src="https://img.shields.io/badge/Protocol-UCI-blue?style=flat-square" alt="Protocol" />
    <img src="https://img.shields.io/badge/CCRL%20Blitz-2647%20%C2%B1%2041%20Elo-brightgreen?style=flat-square" alt="Rating" />
    <img src="https://img.shields.io/badge/License-MIT-lightgrey?style=flat-square" alt="License" />
  </p>
</div>

---

## About the Engine

**Chess v2** is the classical `int[64]` evolution of Chess v1 by Anirudh—built around a zero-allocation `make`/`unmake` core, Zobrist hashing, a Transposition Table, modern selective search pruning with SEE, and expanded tapered positional evaluation. It integrates cleanly with any UCI chess GUI.

### How Chess v2 Thinks

1. **Zero-Allocation Board & Hashing (`int[64]` + `make`/`unmake` + Zobrist)**
   Replaces board copying and move objects with a 1D `int[64]` board, 32-bit bit-packed `int` moves, direct king-square tracking, and incremental 64-bit Zobrist keys for **3-fold repetition detection** and instant move undo.

2. **Transposition Table (`64 MB` Default, Configurable via `Hash`)**
   Caches searched positions, depth bounds (`EXACT` / `LOWER` / `UPPER`), and best moves—both in main search and Quiescence—eliminating redundant transposition work and trying cached best moves first.

3. **Advanced Selective Search (`PVS` + `SEE` + `LMR` + `Singular` + `ProbCut`)**
   Combines Iterative Deepening, half-step Aspiration Windows, node/stability time management, SEE-split Good/Bad captures, Countermove + Capture History + History Malus, `improving`-aware Reverse Futility Pruning, Razoring, Futility Pruning, LMP, IIR, ProbCut, logarithmic LMR, upgraded NMP, Singular Extensions / Multi-Cut, and Quiescence Search with SEE + delta pruning.

4. **Expanded Positional Evaluation (`Tapered PeSTO` + Mobility & Safety)**
   Blends tuned PeSTO middlegame/endgame piece-square tables with **safe piece mobility**, **knight/bishop outposts**, **bad-bishop penalties**, **connected/backward/passed pawn** structure (including king proximity), **king pawn-shield & attacker-danger zones**, and **side-to-move tempo**.

---

## Verified Playing Strength

Tested across **280 blitz games** (`8moves_v3.pgn`, `20s + 0.3s` increment via `fastchess` and `Ordo`) against calibrated CCRL Blitz engines spanning `2,387–2,847` Elo—with **0 crashes, 0 timeouts, and 0 illegal moves**:

| Opponent | CCRL Blitz Rating | Chess v2 Score | W / D / L |
| :--- | :---: | :---: | :---: |
| **Blunder 7.1.0** | 2387 | **31.5 / 40** (78.8%) | 30 / 3 / 7 |
| **Blunder 7.4.0** | 2520 | **29.0 / 40** (72.5%) | 27 / 4 / 9 |
| **Weiss 0.8** | 2608 | **41.5 / 80** (51.9%) | 36 / 11 / 33 |
| **Blunder 8.5.5** | 2662 | **39.5 / 80** (49.4%) | 27 / 25 / 28 |
| **Weiss 0.10** | 2847 | **10.5 / 40** (26.2%) | 6 / 9 / 25 |

* **Combined Anchored Rating (280 games):** **`2,647.3 ± 41.4` CCRL Blitz Elo** (`152.0 / 280`, `54.3%`)
* **Strict Upper-Bracket Rating (120 games vs. 2608 / 2662 / 2847 only):** **`2,618.4 ± 59.0` CCRL Blitz Elo** (`47.0 / 120`, `39.2%`)

---

## Easy Setup (Windows, Mac & Linux)

No coding, no setup commands, and no extra installs needed.

1. **Download** the file for your computer from the [**Releases**](../../releases) page:
   - **Windows:** `chess-v2-windows-x64.exe`
   - **Mac (Apple Silicon):** `chess-v2-macos-arm64`
   - **Linux (x64):** `chess-v2-linux-x64`
2. *(Mac & Linux only)* Allow the file to run by opening Terminal in your download folder and running:
   ```bash
   chmod +x chess-v2-*
   ```
3. **Add to your chess app** (such as **En Croissant**, **Arena**, **CuteChess**, **BanksiaGUI**, or **Lucas Chess**):
   - Open **Engines** → **Add Engine** → choose the file you downloaded.
   - Start playing or analyzing.

---

## Supported UCI Commands & Options

| Command / Option | Support |
| :--- | :--- |
| `uci`, `isready`, `ucinewgame`, `quit` | Full |
| `Hash` (1–1024 MB, default `64`), `Clear Hash` | Full |
| `position startpos` / `position fen ...` + `moves` | Full |
| `go` (`wtime`, `btime`, `winc`, `binc`, `movetime`, `movestogo`, `depth`, `nodes`, `infinite`) | Full |
| `go perft <depth>` & `stop` | Full |

---

## Project Structure

```text
src/
 ├── Main.java               # Program entry point
 ├── Uci.java                # UCI protocol, options & clock management
 ├── Board.java              # 1D int[64] board, undo stack & repetition check
 ├── Zobrist.java            # 64-bit SplitMix64 Zobrist hashing
 ├── Move.java               # 32-bit bit-packed move encoding
 ├── MoveGenerator.java      # make/unmake, pseudo-legal generation & attack checks
 ├── TranspositionTable.java # Power-of-2 primitive hash table
 ├── Search.java             # ID, PVS, SEE, LMR, Singular, ProbCut, pruning & QS
 ├── Evaluator.java          # Tapered PeSTO + mobility, outposts, pawn & king safety
 └── Perft.java              # Move-generation verifier
```

---

## License

Licensed under the [MIT License](LICENSE).

<div align="center">
  <img src="assets/logo.png" alt="Chess v2 Logo" width="140" />
  <h1>Chess v2</h1>
  <p><strong>A fast, zero-allocation Java UCI chess engine — rated ~2,246 CCRL Blitz Elo (+779 Elo over v1).</strong></p>
  <p>
    <img src="https://img.shields.io/badge/Language-Java%2017%2B-orange?style=flat-square" alt="Language" />
    <img src="https://img.shields.io/badge/Protocol-UCI-blue?style=flat-square" alt="Protocol" />
    <img src="https://img.shields.io/badge/CCRL%20Blitz-2246%20%C2%B1%2055%20Elo-brightgreen?style=flat-square" alt="Rating" />
    <img src="https://img.shields.io/badge/License-MIT-lightgrey?style=flat-square" alt="License" />
  </p>
</div>

---

## About the Engine

**Chess v2** is the next-generation upgrade of Chess v1 by Anirudh—rebuilt around a zero-allocation `make`/`unmake` core, Zobrist hashing, a Transposition Table, modern selective search pruning, and expanded positional evaluation. It reaches **~11.9–15.0M NPS** in Perft, searches depth 8 from the starting position in **~275 ms**, and integrates cleanly with any UCI chess GUI.

### How Chess v2 Thinks

1. **Zero-Allocation Board & Hashing (`int[64]` + `make`/`unmake` + Zobrist)**
   Replaces board copying and move objects with a 1D `int[64]` board, 32-bit bit-packed `int` moves, direct king-square tracking, and incremental 64-bit Zobrist keys for **3-fold repetition detection** and instant move undo.

2. **Transposition Table (`64 MB` Default, Configurable via `Hash`)**
   Caches searched positions, depth bounds (`EXACT` / `LOWER` / `UPPER`), and best moves—eliminating redundant transposition work and trying cached best moves first.

3. **Modern Selective Search (`PVS` + `NMP` + `LMR` + `Aspiration` + `QS`)**
   Combines Iterative Deepening, Principal Variation Search, Aspiration Windows, Killer Moves & History Heuristic, Null-Move Pruning, Late Move Reductions, Check Extensions, and Quiescence Search with delta pruning.

4. **Expanded Positional Evaluation (`Tapered PeSTO` + Chess Structure)**
   Blends tuned PeSTO middlegame/endgame piece-square tables with **bishop pair**, **passed/doubled/isolated pawn** scoring, **king pawn-shield & open-file safety**, and **open/7th-rank rook** bonuses.

---

## Verified Playing Strength

Tested in a **160-game blitz gauntlet** (`8moves_v3.pgn`, `20s + 0.3s` increment via `fastchess` and `Ordo`) against calibrated CCRL Blitz engines—with **0 crashes, 0 timeouts, and 0 illegal moves**:

| Opponent | CCRL Blitz Rating | Chess v2 Score | W / D / L |
| :--- | :---: | :---: | :---: |
| **BBC 1.0** | 1862 | **37.0 / 40** (92.5%) | 35 / 4 / 1 |
| **Blunder 6.1.0** | 2106 | **23.5 / 40** (58.8%) | 21 / 5 / 14 |
| **Blunder 7.1.0** | 2387 | **14.5 / 40** (36.3%) | 7 / 15 / 18 |
| **Blunder 7.4.0** | 2520 | **8.5 / 40** (21.3%) | 3 / 11 / 26 |

* **Overall Anchored Rating:** **`2,246.1 ± 55.3` CCRL Blitz Elo** (`83.5 / 160`, `52.2%`)
* **Head-to-Head vs. Chess v1 (50 games, `10s + 0.1s`):** **`48.0 / 50`** (`96.0%`: `46W - 0L - 4D`)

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
 ├── Search.java             # ID, PVS, Aspiration, NMP, LMR, Killers/History & QS
 ├── Evaluator.java          # Tapered PeSTO + pawn, king safety & rook evaluation
 └── Perft.java              # Move-generation verifier
```

---

## License

Licensed under the [MIT License](LICENSE).

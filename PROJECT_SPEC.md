# Pipex — Project Specification

- **App Name:** Pipex
- **Purpose:** Personal read-only market analysis terminal for Android (strictly zero automated trade execution).
- **Timezone:** All clocks, sessions, and event schedules are locked to **East Africa Time (EAT, UTC+3)**.
- **Markets:** Gold (`XAU/USD`), `EUR/USD`, `NAS100`, `S&P 500`, and expandable instruments.
- **Timeframes:** Full MT5 & TradingView timeframe support (`M1`, `M2`, `M3`, `M4`, `M5`, `M10`, `M15`, `M30`, `H1`, `H2`, `H4`, `D1`, `W1`, `MN`) synced cleanly to EAT.
- **Jimmy (In-Built AI Copilot & Instruction Engine):**
  - Conversational AI inside Pipex for discussing live market action, news/macro releases, and trade ideas with cross-chat memory.
  - Executes natural-language/voice app instructions (switching timeframes/symbols, toggling indicators, plotting SMC/ICT zones, running checks).
  - Performs full setup evaluation across any timeframe—calculating entry zones, Stop Loss (SL), Take Profit (TP), lot sizing/risk management, Risk-to-Reward (R:R), exit rules, and confidence level (%)—with a dedicated Scalper Mode when needed.

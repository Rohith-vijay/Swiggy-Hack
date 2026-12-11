# Huddle Windows: status against the idea brief (11 Dec 2026)

Submission is due 22 Dec.

## Checks

| Check | Result |
|---|---|
| Optimiser tests | 27 passed, 14 of them in `test_pool_benchmark.py`: over 12 random windows OR-Tools never needs more runs than a greedy packer, keeps bags at 12 or fewer and food under 20 minutes, and covers every order once |
| Backend tests | 34 passed, 15 of them in `HuddleRulesTests` (one or more per rule below), with the `jdk.net.unixdomain.tmpdir` option noted in `DEMO.md` |
| Frontend build | Passed |
| Click-through in a browser (11 Dec, after the pooled-window rules) | Mess vote opens a window, chat orders, per-restaurant countdowns, price lock, neighbours, cutoff and confirmation, one student unpaid and dropped, orders sent, demo-constraint host orders, money panel, sold-out swap and refund, rider picks up and arrives, grace period moves bags with no fee, too-small window (normal delivery and cancel free), 100-person window with a full kitchen and 9 runs, Student Web starting a window and adding a dish |
| Upgrade of an existing local database | Two missing columns found and added to `schema-upgrade.sql` (`arrived_at`, `sim_clock_offset_minutes`) |
| Real Swiggy account | **Tested 11 Dec 2026.** Sign-in, addresses, search, menus, live window and real cart prices worked, and the cart was emptied; no order placed. Fixed during the test: optional add-ons no longer block pricing, and sponsored "(Ad)" listings are never the main restaurant |

## Rules of the pooled window (11 Dec)

| Rule | State |
|---|---|
| One model for Student Web and Group Chat | Done. `/student/gate-windows` shows the same pools, fees, gates and data as the chat. Old individual-order pricing (₹45 base, ₹41 if coordinated, ₹4 credit, 5% charges) removed; old page kept as legacy, not routed |
| No headcount caps | Done. Student Web's 15-item and participant caps and the "window is full" check are gone |
| Rider capacity adds runs to the same window | Done. 12 orders per run (setting); the optimiser adds runs |
| Restaurant capacity per window | Done. Only that restaurant shows "Full for 9:00 PM"; the window stays open |
| Prototype MCP limit | Done. Host orders split at ₹1,000 a cart, one restaurant each, labelled "Demo constraint" |
| Per-restaurant cutoff and countdown | Done. Window start − (cook + ride + 10-min buffer); simulated per-window clock |
| Reserved → Confirmed → Paid → Preparing → On the way → Arrived | Done, shown per member |
| 5-minute pay window, unpaid dropped before ordering, host told | Done |
| Fallback under 3 at cutoff: normal delivery at ₹X or cancel free | Done |
| Missed → credited | Done, automatic |
| Join after cutoff: next window or normal delivery | Done |
| Item unavailable after confirmation: swap or refund only those members | Done; unresolved lines are refunded at pickup |
| Delivery cost = pickups × ₹35 + runs × ₹30 (illustrative) | Done |
| Fee = max(₹15, solo − 60% of the member's saving) | Done; 60/40 is a setting |
| Price lock: join fee is the maximum, only drops | Done; Swiggy absorbs extra runs |
| "Joining doesn't save you money right now" | Done |
| Money breakdown per window | Done: students' saving, rider payout formula, delivery cost, Swiggy delivery surplus, platform fees, commission estimate labelled as Swiggy's company-wide average |
| 100-person test | Done. Offline estimate: 9 runs, 12 pickups, ₹690. OR-Tools in the click-through: 9 runs, 10 pickups, ₹620. Every member pays at least ₹15 and saves; surplus positive |
| Private 4-digit code and delegation | Kept. The delegate becomes the floor runner with the proposed ₹15 reward |
| Late-pickup fee | Removed. 5-minute grace, then delegate, runner or gate shelf |

## Features from the brief

| Feature | State |
|---|---|
| F1 Group chat | In-app simulator that reads plain English by fixed phrase rules. Telegram bot not built. It missed "one veg biryani" in the click-through (the menu calls it Paneer Subz Dum Biryani) |
| F2 Shared window | Done, with a simulated clock per window |
| F3 Falling fee | Done, new formula above |
| F4 Mess trigger | Done. One vote per student, at least 2 votes |
| F5 Extra restaurants | Unlock at 2 members, who alone pay its pickup; up to 4 per window (route length, a setting) |
| F6 Split pay | Placeholder UPI ID; host confirms; 5-minute deadline |
| F7 Floor runner | Done; delegate becomes runner |
| F8 On-time promise | Done; arrival is simulated |
| F9 Rider pay | Done |
| F10 Curated menu | `search_restaurants` when connected, sample list otherwise |
| F11 Fallback | Done, per-member choice |

## Limits of the pricing

- All delivery costs, rider pay, rewards and credits are our assumptions.
- The commission figure is Swiggy's reported company-wide take rate, not this product's. Those orders would earn it ordered alone too.
- The fee estimate on the ladder rises slightly when a part-filled extra run starts, so the ladder shows full-bag sizes (3, 6, 12, 24, 96). The price lock means a member already in never sees that rise.
- With the defaults, fees rarely reach the ₹15 floor (about ₹22 at 100 students).
- A late window loses money: in the demo window, ₹124 of surplus becomes −₹16 after the runner reward and five ₹25 credits.
- Taxes and packaging charges are not split between members. The Swiggy cart reference has no platform fee field, so live windows use the ₹17.58 setting.

## Decisions for the team

- Is a ₹25 late credit per member affordable at these margins?
- Is the 60/40 saving split, and the ₹35/₹30 cost assumption, what you want to defend?
- Should payment be verified instead of host-confirmed?
- Which gate address to use for live calls. KL University bans delivery, and the sample data uses KL gate names.
- The "FFT 2.0" Claude Doc still recommends Campus Mode without pooling. Update it so the deck and prototype agree.
- Registration closed on 7 Dec per that doc. Confirm the team is registered.

## Before recording

1. Connect a real Swiggy account and run the live path.
2. Decide the questions above.
3. Check the borrowed-ideas claims on the first page against your own sources.

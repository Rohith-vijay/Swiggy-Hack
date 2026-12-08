# Huddle Windows: status against the idea brief (8 Dec 2026)

Submission is due 22 Dec.

## Checks

| Check | Result |
|---|---|
| Optimiser tests | 13 passed |
| Backend tests | 15 passed (with the `jdk.net.unixdomain.tmpdir` option noted in `DEMO.md`) |
| Frontend build | Passed |
| Click-through in a browser (after the chat changes) | All 14 scripted chat lines, cutoff, split pay, runner, late credit, rolls window, too-small and late windows, Student Web order, Ops scenario, batch page, Economics and MCP pages |
| Upgrade of the existing local database | Passed on a copy |
| Real Swiggy account | **Not tested.** Only a mock of the published reference |

## Features

| Feature | State |
|---|---|
| F1 Group chat | In-app simulator that reads plain English by fixed phrase rules: complaints, orders, several dishes, "same for me", cancel, fee questions, proposing a window. Small talk gets no reply. Telegram bot not built |
| F2 Shared window | Done. Typed time is used; students from another gate are refused. One hostel group; cutoff by button |
| F3 Falling fee | Done. Per member: drop ÷ all members + pickup ÷ members at their restaurant, ₹15 floor, no cap. Differs from the brief's single shared fee, by the team's change |
| F4 Mess trigger | Done. One vote per student, at least 2 votes |
| F5 Second restaurant | Done. Unlocks at 2 members, who alone pay its pickup; others' fees never rise. Locked orders are left out at cutoff |
| F6 Split pay | Done with a placeholder UPI ID; host confirms |
| F7 Floor runner | Done with checklist |
| F8 On-time promise | Done: arrival after the window end issues credits. Arrival is simulated |
| F9 Rider pay | Done |
| F10 Curated menu | Done: `search_restaurants` when connected, sample list otherwise |
| F11 Fallback | Done. No separate solo orders are created |
| Solo price comparison (new) | Done. Real cart delivery charge when live, ₹45 illustrative otherwise. Anyone paying more pooled is told, and it is not shown as a saving |
| Window money (new) | Done: students saved, delivery cost saved, rider payout, "Swiggy earns" |

## Limits of the pricing

- "Swiggy earns" is commission plus platform fee on the whole order. Those orders would earn it ordered alone too, so it is not a gain from pooling. A reported take rate may already include customer fees; the 26.1% definition could not be checked in the shareholder letter itself.
- The Swiggy cart reference has no platform fee field, so live windows use the ₹17.58 setting.
- Taxes and packaging charges are not split between members.
- A late window loses money: in the demo, ₹33 of delivery margin becomes −₹107 after the ₹15 runner reward and five ₹25 credits.
- On the Ops page, the older slot-versus-batching experiment shows slots costing more per order in the normal scenario.

## Decisions for the team

- Keep the platform fee in "Swiggy earns", or show commission only?
- Is a ₹25 late credit per member affordable at these margins?
- Host pays upfront, or pay to join? The prototype assumes the host pays.
- Are the cost, rider-pay and reward defaults in `DEMO.md` what you want to defend?
- Which gate address to use for live calls. KL University bans delivery, and the sample data uses KL gate names.
- The "FFT 2.0" Claude Doc still recommends Campus Mode without pooling. Update it so the deck and prototype agree.
- Registration closed on 7 Dec per that doc. Confirm the team is registered.

## Before recording

1. Connect a real Swiggy account and run the live path.
2. Decide the questions above.
3. Check the borrowed-ideas claims on the first page against your own sources.

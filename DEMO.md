# Swiggy Huddle Windows: complete demo guide

Hostel students join a shared delivery window to one gate. The more who join, the less each pays for delivery, and anyone who would not save is told so. This is a student team prototype, not a Swiggy product.

**Contents:** [Setup](#1-setup) · [Before each take](#2-before-each-take) · [Full demo](#3-full-demo-step-by-step) · [3-minute cut](#4-three-minute-cut) · [Feature list](#5-everything-there-is-to-show) · [Why it works](#6-why-this-works-for-the-hackathon) · [Judge questions](#7-questions-judges-may-ask) · [Real vs simulated](#8-what-is-real-and-what-is-simulated) · [Fee rules and assumptions](#9-fee-rules-and-assumptions) · [Live Swiggy](#10-connecting-a-real-swiggy-account) · [Submission checklist](#11-before-you-submit-due-22-dec-2026)

## 1. Setup

Install once: Java 21, Maven 3.9+, Python 3.11+, Node.js 20+. Then:

```powershell
pip install -r optimizer\requirements.txt
```

Start everything:

```powershell
.\start-all.ps1
```

macOS or Linux: `./start-all.sh`. Open `http://localhost:5173`. The backend takes about a minute on the first start.

| Service | Address |
|---|---|
| Frontend (React) | `http://localhost:5173` |
| Backend (Spring Boot, H2) | `http://127.0.0.1:8080` |
| Optimiser (FastAPI, OR-Tools) | `http://127.0.0.1:8001` |

| Problem | Fix |
|---|---|
| Page says it can't reach the backend | Wait for the backend window to print "Started", then reload |
| "Unable to establish loopback connection" | Use `start-all.ps1`, which sets `jdk.net.unixdomain.tmpdir` to `C:\Users\Public\jtmp` |
| Backend build says the jar is in use | Close the old backend window first |
| Rider plan says "estimate" | The optimiser is not running |

## 2. Before each take

1. Open the first page and press **Start a fresh demo**.
2. Set the browser to full screen at 100% zoom, 1366×768 or wider, so chat and window sit side by side.
3. Turn off notifications. Close other tabs.
4. In the chat, the orange **Demo line** button sends the next scripted message as the right student. You can also type your own.

## 3. Full demo, step by step

About 6 minutes. Amounts are what the default settings show.

### Part A: the problem (30 s), page **Demo Story**

Say: "Hostel students often skip a bad mess dinner. Ordering alone means each person pays a full delivery fee, and each order is a separate trip to the same gate."

### Part B: the new idea, page **Group Chat**

| # | Do | On screen | Say |
|---|---|---|---|
| 1 | Demo lines 1 and 2 | Bot reads two complaints as 2/5 and opens a 9:00–9:15 PM window at Gate 2 | Nobody has to learn a command. A bad mess night starts the order |
| 2 | Line 3, then tap **Paneer** | Mobina pays ₹65, "Joining doesn't save you money right now" | One person alone gains nothing, and we say so |
| 3 | Line 4 | A comment about the food; the bot stays quiet | It behaves like a group chat, not a form |
| 4 | Line 5 | Two joined, ₹33 each, note "no raita" kept | The second person halves the fee |
| 5 | Line 6 | Pizza waits: at most ₹28 delivery + ₹17.58 platform fee. Others unchanged | A second restaurant must be wanted by two |
| 6 | Line 7, "same pizza for me" | Pizza unlocked, all four pay ₹25 | Two restaurants, one delivery window |
| 7 | Line 8 | Paneer tikka roll refused: two restaurant limit | Limits keep the route short and the food warm |
| 8 | Line 9 | Chicken 65 and a Coke added; five joined, biryani side ₹18 | One sentence, two dishes |
| 9 | Line 10 | Bot answers with Mobina's fee | Anyone can check their own price |
| 10 | **Add 4 simulated neighbours** | 9 joined, biryani side ₹15, pizza side ₹21; Mobina saves ₹30 | The fee falls to a floor as the hostel joins |
| 11 | **Skip to 8:20 PM cutoff** | 9 deliveries become 2 runs, with cooking start times | OR-Tools plans the runs. It is 2 and not 1 because a rider carries 10 items |
| 12 | Scroll the money panel | Students save ₹258, delivery cost saved ₹291, riders ₹114 | Who gains, and what each number assumes |
| 13 | **Host confirms (dry run)** | Five UPI QR codes, each food + delivery + platform fee | No order is placed. Nobody pays for anyone else |
| 14 | **I paid**, then **Host: confirm receipt** | One payment confirmed | The host checks money by hand |
| 15 | **Mobina volunteers to collect**, **Rider picks up** | Runner checklist, +₹15 reward (proposed) | One student walks down instead of five |
| 16 | **Rider arrives 15 min late**, **mark collected** | ₹25 credit each; delivery margin turns to −₹107 | The promise has a real cost, and we show it |

### Part C: more food and the failure cases

| # | Do | On screen | Say |
|---|---|---|---|
| 17 | Demo line 11 | A 10:00 PM window opens with Campus Chai & Rolls | Any student can start another window |
| 18 | Lines 12 to 14 | Roll ₹65, then ₹33 with "same", then ₹22 with Maggi and chai | Dinner, snacks and chai use the same rules |
| 19 | **Show a too-small window** | Two students: normal delivery | Under 3 there is no pool, and nobody is stuck |

### Part D: what we built before this idea

Say first: "Before pooled windows, we built Gate Windows, where each student orders alone and picks a 15-minute slot. The routing engine and Swiggy connection come from it. Its prices are the old model's."

| # | Page | Do | Point to show |
|---|---|---|---|
| 20 | **Student Web** | Browse Restaurants → Royal Spice → ADD → View Cart → Change Gate → pick a slot → Review Order & Confirm → tick the box → Confirm | Gate and slot choice, confirmation guard, order timeline, window changes before pickup |
| 21 | **Ops & Map** | Press **4-Student Scenario** | Three orders share one run; the fourth is kept separate because of detour |
| 22 | **Ops & Map** → Inspect Batch 1 | **Start Pickups**, **Arrive at Gate (Notify)** | Route on a map, the reason for the grouping, gate alert |
| 23 | **Ops & Map** | **Rider Capacity = 2** or **Delay Rest. C** | The plan changes when conditions change |
| 24 | **Swiggy MCP** | Scroll both capability lists | Exactly what comes from Swiggy and what we simulate |
| 25 | **Economics** | Change the number of students and restaurants | One window's money, next to Swiggy's published figures |

Do 21 after 20: the scenario button clears the older orders. Do not show the **Mode A vs Mode B** table on the Ops page as a selling point. In the normal scenario it shows the old slot model costing more per order than ordinary batching (see question 6 below).

### Part E: close (30 s)

Say: "Students pay less when enough of them join, and are told when they would not. The same dinner reaches one gate in fewer trips. We need Swiggy for three things we simulated: pooled carts, batched dispatch and split payment. We want to test it with one hostel."

## 4. Three-minute cut

| Time | Steps |
|---|---|
| 0:00–0:20 | Part A |
| 0:20–1:30 | Steps 1, 2, 4, 5, 6, 10 |
| 1:30–2:15 | Steps 11, 12, 13, 16 |
| 2:15–2:40 | Steps 22 and 24 |
| 2:40–3:00 | Part E |

## 5. Everything there is to show

**Huddle Windows (current idea)**

| Feature | Where | Step |
|---|---|---|
| Plain-language group chat, small talk ignored | Group Chat | 1, 3 |
| Mess rating opens a window | Group Chat | 1 |
| Typed orders, notes, several dishes, "same for me", cancel | Group Chat | 4, 6, 8 |
| Ten sample restaurants, six offered per chat window; menus with biryani, pizza, noodles, burgers, tiffins, rolls, drinks, desserts | Window menu | 18 |
| Falling fee with floor, no cap | Fee panel | 2, 4, 10 |
| Honest solo price comparison | Fee panel | 2, 10 |
| Second restaurant unlocks at 2; at most 2 | Chat and fee panel | 5, 6, 7 |
| Cutoff, rider runs, cooking start times, rider pay | Rider plan | 11 |
| Money breakdown | Rider plan, Economics | 12, 25 |
| UPI split pay, dry run badge | Split pay | 13, 14 |
| Floor runner and checklist | Collect at the gate | 15 |
| On-time promise and credits | Collect at the gate | 16 |
| Fallback when too few join | Button | 19 |

To say "cancel": type `count me out` while the window is open.

**Earlier Gate Windows layer:** steps 20 to 24.

## 6. Why this works for the hackathon

The brief we are working to weighs the business case at 70% and the prototype video at 30%, so end on the business, not the screens.

| Point | What supports it | Still to prove |
|---|---|---|
| A real, narrow problem: hostel gates, a fixed dinner hour, weak mess nights | Our own campus experience | A student survey with numbers |
| Students have a reason to invite others | The fee falls from ₹65 alone to ₹15 | That they do invite |
| It is honest with the customer | Says when joining does not save money; the platform fee never counts as a saving | |
| Swiggy makes fewer trips for the same food | Demo window: 9 deliveries become 2 runs | Real trip costs; ours are assumptions |
| Possible extra orders on bad mess nights | The mess trigger | Not measured at all. Present as a hypothesis |
| It fits what Swiggy offers developers | Restaurants, menus and cart prices through Food MCP | A run with a real account |
| It adds something | Swiggy already has scheduled delivery, rider batching and group ordering. This adds a shared drop point with a falling fee, split pay and a floor runner | |
| It learns from others | Pinhaofan, Foodsby, DoubleDash, Piggyback, Grab (first page) | Check each claim against its source |
| We tested the edges | Too few students, a third restaurant, a late rider | |

## 7. Questions judges may ask

1. **Do riders earn less?** As a group, yes. Under our rates, 9 solo trips would pay about ₹351 and the 2 pooled runs pay ₹114. Each run pays more than a solo trip, but there are fewer. This needs rider consultation and a pilot.
2. **Does Swiggy make money?** Delivery fees minus delivery costs is ₹33 in the demo window, ₹18 after the runner reward. A late window loses money (−₹107).
3. **What is "Swiggy earns"?** Commission at 26.1% plus platform fees on the whole order. Those orders would earn it ordered alone too, so it is not a gain from pooling, and adding the platform fee may count it twice.
4. **Does KL University allow this?** No. Outside delivery is banned there. The demo uses KL names for a model of a campus where delivery stops at the gate. Name a real gate-delivery campus only after you have confirmed its rule.
5. **Is the chat AI?** No. It follows fixed English phrase rules. It does not read Telugu or Hindi, and it can miss unusual phrasing.
6. **Does batching by slot always help?** No. Our earlier experiment shows fixed slots costing more per order than ordinary batching in some scenarios. Huddle pools people who chose the same window and gate, and that still needs a pilot to prove.
7. **What if the host is not paid?** The prototype has no payment check. Pay-to-join is an open decision.

## 8. What is real and what is simulated

| From Swiggy Food MCP, when connected | Simulated or assumed |
|---|---|
| Saved addresses | Pooling several people into one rider run |
| Restaurants open and fast enough for the window | Rider movement, arrival time, late credits |
| Menus | Restaurant map positions (estimated from distance) |
| Each member's solo cart price: items, delivery charge, taxes, total | Mess menu, ratings and join forecast |
| | All delivery fees, rider pay, runner reward, credit amounts |
| | Group chat (no WhatsApp or Telegram bot) |

Without a connected account, every restaurant and price is sample data we wrote. `place_food_order` and `confirm_order` are blocked in the backend (`gatewindows.swiggy-mcp.allow-live-orders: false`).

## 9. Fee rules and assumptions

- Delivery fee = ₹30 drop ÷ all members in the window + ₹35 pickup ÷ members at your restaurant, rounded up, never below ₹15. No cap. Order from both restaurants and you pay a share of both pickups.
- The second restaurant counts once 2 members order from it. Until then the order waits, and at cutoff it is left out.
- Solo price = delivery charge + platform fee. Live windows use your real Swiggy cart; sample windows use ₹45, labelled illustrative.

Change the numbers through `POST /api/config`.

| Setting | Default | Whose number |
|---|---|---|
| Pickup and drop cost used in the fee | ₹35, ₹30; floor ₹15 | Ours |
| Solo delivery price in sample windows | ₹45 | Ours, illustrative |
| Delivery cost of one solo trip | ₹45 | Ours |
| Rider pay | ₹20 per pickup, ₹15 per drop, ₹4 per item | Ours |
| Floor runner reward, late credit | ₹15, ₹25 per member | Ours |
| Items one rider carries | 10 | Ours |
| Minimum pool, cutoff, window length | 3 students, 40 minutes before, 15 minutes | Ours |
| Mess trigger | average 2.5 or lower from at least 2 students | Ours |
| Food per student on the Economics page | ₹250 | Ours |
| Platform fee | ₹17.58 | Swiggy's published fee incl. GST, March 2026 |
| Take rate | 26.1% | Swiggy's reported company-wide food delivery figure, Q2 FY27 |

The last two describe all of Swiggy, not this product.

**Economics page default** (8 students, 6 and 2): students save ₹226, delivery cost saved ₹273, rider ₹87, ₹32 left after the runner reward, "Swiggy earns" ₹662.64.

**UPI:** QR codes use the placeholder `demo-host@invalid`, so no money can move. To show a real ID, set `HUDDLE_HOST_VPA` and `HUDDLE_HOST_NAME` to the host's own, with their consent, and keep it out of the public video.

## 10. Connecting a real Swiggy account

1. Open **Swiggy MCP** and sign in.
2. On Group Chat, choose a saved address under **Deliver new windows to**.
3. Open a new window by typing `anyone up for biryani at 9?`. It is badged **Live Swiggy MCP** only if Swiggy returned restaurants; otherwise it says **Sample data** and shows the reason.
4. Add items, then **Get real solo prices**. For each person this fills your Swiggy cart, reads delivery charge and total, and empties the cart. It stops if your cart already has items.

**This path has only been tested against a mock built from Swiggy's published reference. Try it with a real account before recording.** Items that need a size or add-on choice cannot be priced yet. Hide your address in the recording.

## 11. Before you submit

The [official site](https://www.foodforthoughtchallenge.in/), read on 8 Dec 2026, gives 22 Dec 2026 for submission and marks it subject to confirmation. The Internshala listing says **15 Dec**. Check the date, or finish by the 15th.

The prototype video script is in [video/SCRIPT.md](video/SCRIPT.md).

- [ ] Confirm the team is registered (the official site says registration closed on 7 Dec).
- [ ] Business case: a PDF of up to 5 slides covering Campus Insight, Proposed Solution, User Journey & Experience, Business Impact and Execution Plan.
- [ ] Primary research is mandatory. Survey hostel students: how often they skip mess dinner, order alone, and would wait for a window. Put the real numbers and what they changed in the deck.
- [ ] Video: submit an accessible link. No length limit is stated. Do not post it publicly: that needs Swiggy's approval.
- [ ] Find out which campus rule you are designing for, and say that KL University does not allow outside delivery.
- [ ] Run the live Swiggy path once, or say plainly in the video that the data is sample data.
- [ ] Decide: keep the platform fee in "Swiggy earns"? Is a ₹25 late credit affordable? Does the host pay first or do members pay to join?
- [ ] Check the borrowed-ideas figures on the first page against their sources.
- [ ] Make the deck and the "FFT 2.0" document describe the same idea as this prototype.
- [ ] Record, then watch once with sound to check every number you say is on screen.

## Not built

WhatsApp or Telegram bot, payment verification, real order placement (deliberately out), more than one hostel group, daily reset of ratings (use Reset), and a cutoff timer (it is a button).

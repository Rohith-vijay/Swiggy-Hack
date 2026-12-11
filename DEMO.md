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

Every window has its own clock (the dark bar on the window card). Move it with **+5 min** or **Skip to …**, which jumps to the next cutoff or pay deadline. Each restaurant closes on its own clock: window start − (cook time + ride + 10-min buffer).

| # | Do | On screen | Say |
|---|---|---|---|
| 1 | Demo lines 1 and 2 | Bot reads two complaints as 2/5 and opens a 9:00–9:15 PM window at Gate 2. "Royal Spice Biryani orders close 8:27 PM (in 29 min)" | Nobody has to learn a command. A bad mess night starts the order |
| 2 | Line 3, then tap **Paneer** | Mobina ₹65, "locked: it can only drop", "Joining doesn't save you money right now" | One person alone gains nothing, and we say so |
| 3 | Line 4 | A comment about the food; the bot stays quiet | It behaves like a group chat, not a form |
| 4 | Line 5 | Two joined, ₹38, note "no raita" kept | The second person cuts the fee, and nobody's fee can rise later |
| 5 | Line 6 | Pizza waits: at most ₹35 delivery + ₹17.58 platform fee. Others unchanged | An extra restaurant must be wanted by two |
| 6 | Line 7, "same pizza for me" | Pizza unlocked, four joined, Meghana ₹33 | Two restaurants, one delivery window |
| 7 | Line 8 | Paneer tikka roll waits for one more person, like the pizza did | There is no headcount cap. Only rider bags, kitchen capacity and the demo cart limit shape a window |
| 8 | Line 9 | Chicken 65 and a Coke added; five joined, biryani side ₹29, pizza side ₹33 | One sentence, two dishes |
| 9 | Line 10 | Bot answers with Mobina's fee | Anyone can check their own price |
| 10 | **Add 4 simulated neighbours** | 9 joined, biryani side ₹23, pizza side ₹31; Mobina saves ₹22. Restaurant chips count down: "Orders close in 29 min" | More people, cheaper. The fee shown at join is the most you pay |
| 11 | **Skip to …** until 8:27 PM | Biryani and pizza lock: "Confirmed, final delivery fee … Pay by 8:32 PM". Status row: Reserved → Confirmed | Orders go by time, not headcount. At cutoff the list is sent whoever joined |
| 12 | **I paid** for all but one student, then **Skip to 8:32 PM** | The unpaid student is dropped before the order is sent; "Host: … hadn't paid by 8:32 PM" | Nobody's money is at risk for someone else |
| 13 | (or **Demo: everyone pays**, then **Close pay window and send orders**) | Rolls never reached 2 by 8:34, so Sai Teja is told to order separately. 9 deliveries become 1 run with 2 pickups. Host orders: biryani split into two carts, labelled **Demo constraint** | OR-Tools plans the runs. The split is only the prototype's one-account, ₹1,000-a-cart limit |
| 14 | Scroll the money panel | Students save ₹182; delivery cost ₹100 (2 pickups × ₹35 + 1 run × ₹30, illustrative); rider payout ₹99 (₹20 per pickup + ₹15 per drop + ₹4 per item); Swiggy delivery surplus ₹124; platform fees ₹158.22; commission estimate ₹557.24 | Who gains, and what each number assumes |
| 15 | On Rohith's bag choose **Entrust Mobina** | Mobina becomes the floor runner, +₹15 reward (proposed); the 4-digit code goes privately to her | One student walks down instead of five |
| 16 | **Rider picks up**, **Rider arrives 15 min late** | Arrived 9:22 PM; ₹25 credit for each of 5 members, automatically; surplus turns to −₹16 | The promise has a real cost, and we show it |
| 17 | **Simulator: advance clock +2m** three times | After the 5-minute grace, bags move: Rohith's to Mobina (his delegate), the others to the runner, Mobina's own to the gate shelf. "No fines" | No late-pickup fee. Bags are never left with the rider |

The prices in the example are with the default settings and sample data.

### Part C: more windows and the failure cases

| # | Do | On screen | Say |
|---|---|---|---|
| 18 | Demo line 11 | A 10:00 PM window opens with Campus Chai & Rolls, "Needs 3 to pool, no upper limit" | Any student can start another window |
| 19 | Lines 12 to 14 | Roll ₹65, then ₹38 with "same", then ₹31 with Maggi and chai | Dinner, snacks and chai use the same rules |
| 20 | In the 9:00 window, type "add a chicken biryani for me" as Meghana | "Meghana, orders for 9:00 PM–9:15 PM are closed. Join the 10:00 PM–10:15 PM window, or order normally at about ₹62.58" | Late joiners get the next window or normal delivery |
| 21 | Before sending, press **… sold out** under "Who's in" | Only the students with that dish see **Swap** or **Refund**; the window continues | One missing item does not cancel anyone else |
| 22 | **Show a too-small window** | Two students at cutoff: each chooses **Switch to normal delivery at ₹62.58** or **Cancel free** | Under 3 there is no pool, and nobody is stuck |
| 23 | **Show a 100-person window** | 100 students across 4 restaurants. Biryani shows "Full for 10:00 PM" while the others stay open. Step through the cutoffs, then send: about 9 runs and 10–12 pickups (≈ ₹620–690), every member at least ₹15 and saving, Swiggy surplus positive | Full bags add rider runs to the same window. Nobody is turned away |
| 24 | **Show a late window** | A rider misses the window: credits issued automatically | |

### Part D: Student Web on the same windows

Student Web (**Student Web** tab, or **Pooled gate window** on the delivery-mode screen) shows the same pooled windows as the chat: same fees, gates, cutoffs and data, for the student picked at the top. Start a window, add dishes from the menu, see your locked fee, status, pay and pickup code. The old individual-order Gate Windows pricing (₹45 base, "₹41 if coordinated", ₹4 credit, 5% charges) and its 15-item and headcount caps are gone. The old page is kept in the code as `StudentWebPage.jsx` (legacy, not routed).

| # | Page | Do | Point to show |
|---|---|---|---|
| 25 | **Student Web** | Start a window, add a dish, open the window from the list | One model across chat and web |
| 26 | **Ops & Map** | Press **4-Student Scenario** | Three orders share one run; the fourth is kept separate because of detour |
| 27 | **Ops & Map** → Inspect Batch 1 | **Start Pickups**, **Arrive at Gate (Notify)** | Route on a map, the reason for the grouping, gate alert |
| 28 | **Swiggy MCP** | Scroll both capability lists | Exactly what comes from Swiggy and what we simulate |
| 29 | **Economics** | Change the number of students and restaurants | One window's money, next to Swiggy's published figures |

Do not show the **Mode A vs Mode B** table on the Ops page as a selling point. It describes the old slot model.

### Part E: close (30 s)

Say: "Students pay less the more of them join, never more than the price they saw, and are told when joining would not save them money. The same dinner reaches one gate in fewer trips. We need Swiggy for three things we simulated: pooled carts, batched dispatch and split payment. We want to test it with one hostel."

## 4. Three-minute cut

| Time | Steps |
|---|---|
| 0:00–0:20 | Part A |
| 0:20–1:30 | Steps 1, 2, 4, 5, 6, 10 |
| 1:30–2:20 | Steps 11, 12, 13, 14, 16 |
| 2:20–2:40 | Step 23 |
| 2:40–3:00 | Part E |

## 5. Everything there is to show

| Feature | Where | Step |
|---|---|---|
| Plain-language group chat, small talk ignored | Group Chat | 1, 3 |
| Mess rating opens a window | Group Chat | 1 |
| Typed orders, notes, several dishes, "same for me", cancel | Group Chat | 4, 6, 8 |
| No headcount cap; full bags add runs to the same window | Window card, 100-person window | 7, 23 |
| Per-restaurant cutoff and countdown; kitchen "Full for 9:00" | Restaurant chips | 10, 23 |
| Price lock: fee shown at join is the most you pay | Fee panel, chat replies | 2, 4, 10 |
| Honest "joining doesn't save you money right now" | Fee panel | 2 |
| Reserved → Confirmed → Paid → Preparing → On the way → Arrived | Who's in | 11–17 |
| 5-minute pay window; unpaid dropped before ordering | Split pay, chat | 12 |
| Fallback: normal delivery or cancel free | Who's in | 22 |
| Join after cutoff: next window or normal delivery | Chat | 20 |
| Sold-out item: swap or refund only those students | Who's in | 21 |
| Demo-constraint host orders | Rider plan | 13 |
| Money breakdown with labelled assumptions | Rider plan, Economics | 14, 29 |
| Private 4-digit code, delegate as floor runner, runner reward | Collect at the gate | 15 |
| 5-minute grace, then delegate/runner/shelf; no late fee | Collect at the gate | 17 |
| Late rider: automatic credit | Collect at the gate | 16, 24 |
| Student Web on the same windows | Student Web | 25 |

To say "cancel": type `count me out` while your restaurant is still open.

## 6. Why this works for the hackathon

The brief we are working to weighs the business case at 70% and the prototype video at 30%, so end on the business, not the screens.

| Point | What supports it | Still to prove |
|---|---|---|
| A real, narrow problem: hostel gates, a fixed dinner hour, weak mess nights | Our own campus experience | A student survey with numbers |
| Students have a reason to invite others | The fee falls from ₹65 alone to about ₹22, and never rises after you join | That they do invite |
| It is honest with the customer | Says when joining does not save money; the platform fee never counts as a saving | |
| Swiggy makes fewer trips for the same food | Demo window: 9 deliveries become 1 run; 100 students need about 9 runs | Real trip costs; ours are assumptions |
| Possible extra orders on bad mess nights | The mess trigger | Not measured at all. Present as a hypothesis |
| It fits what Swiggy offers developers | Restaurants, menus and cart prices through Food MCP | A run with a real account |
| It adds something | Swiggy already has scheduled delivery, rider batching and group ordering. This adds a shared drop point with a falling fee, split pay and a floor runner | |
| It learns from others | Pinhaofan, Foodsby, DoubleDash, Piggyback, Grab (first page) | Check each claim against its source |
| We tested the edges | Too few students, unpaid members, a sold-out dish, a full kitchen, a late rider, 100 students | |

## 7. Questions judges may ask

1. **Do riders earn less?** As a group, yes. Each run pays more than a solo trip, but there are fewer runs: ₹99 for the demo window's one run. Rider pay is ₹20 per pickup + ₹15 per drop + ₹4 per item, our assumption. This needs rider consultation and a pilot.
2. **Does Swiggy make money?** The Swiggy delivery surplus (fees collected minus rider payout, runner reward and credits) is ₹124 in the demo window, and positive in the 100-person window. A late window loses money (−₹16 after ₹125 of credits).
3. **Why does each student pay what they pay?** Fee = max(₹15, solo fee − 60% of the saving pooling creates for them). Swiggy keeps the other 40%. The fee shown when you join is the most you pay: it can only drop, and Swiggy absorbs extra rider runs.
4. **What is the commission number?** An estimate at 26.1%, Swiggy's reported company-wide average take rate ("over 26%" on the Q2 FY27 call), not this product's real number. Those orders would earn it ordered alone too, so it is not a gain from pooling.
5. **Does KL University allow this?** No. Outside delivery is banned there. The demo uses KL names for a model of a campus where delivery stops at the gate. Name a real gate-delivery campus only after you have confirmed its rule.
6. **Is the chat AI?** No. It follows fixed English phrase rules. It does not read Telugu or Hindi, and it can miss unusual phrasing.
7. **Does batching by slot always help?** No. Our earlier experiment shows fixed slots costing more per order than ordinary batching in some scenarios. Huddle pools people who chose the same window and gate, and that still needs a pilot to prove.
8. **What if someone does not pay?** Each confirmed student has 5 minutes after their restaurant's cutoff. Anyone unpaid is dropped before the order is sent and the host is told. Payment is still confirmed by hand, not verified.
9. **Why is there no size limit?** Because more people make it cheaper. The only limits are a rider bag (12 orders; a full bag adds a run to the same window), a restaurant's capacity per window (only that restaurant shows "Full"), and the prototype's one-account, ₹1,000-a-cart Swiggy limit (the window is placed as several host orders, labelled "Demo constraint").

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

- **Delivery cost** of a window = pickups × ₹35 + rider runs × ₹30 (illustrative assumption). A run carries up to 12 orders; one student's cart is one order. Bags are filled largest restaurant first.
- **Each student's share** = runs × ₹30 ÷ everyone in the window + their restaurant's pickups × ₹35 ÷ students at that restaurant.
- **Fee** = max(₹15, solo fee − 60% × (solo fee − share)), rounded up. The 60/40 split is a setting.
- **Price lock:** the fee shown when you join is your maximum. It only drops. Swiggy absorbs extra runs. Changing your own restaurants resets the lock to the new fee. At your restaurant's cutoff the fee becomes final.
- If the pooled fee + platform fee would not beat ordering alone, the window says "Joining doesn't save you money right now".
- An extra restaurant counts once 2 students order from it; until then the order waits, and at that restaurant's cutoff it is left out. At most 4 restaurants per window (route length and food temperature; a setting).
- **Cutoff** per restaurant = window start − (cook time + ride + 10-min buffer). Then 5 minutes to pay.
- Solo price = delivery charge + platform fee. Live windows use your real Swiggy cart; sample windows use ₹45, labelled illustrative.

Change the numbers through `POST /api/config`.

| Setting | Default | Whose number |
|---|---|---|
| Pickup and run cost used in the fee | ₹35, ₹30; floor ₹15 | Ours, illustrative |
| Student share of the saving | 60% (Swiggy 40%) | Ours |
| Orders per rider run | 12 | Ours |
| Restaurant capacity per window | 40 orders | Ours |
| Restaurants per window | 4 | Ours |
| Cutoff buffer, pay window | 10 min, 5 min | Ours |
| Prototype cart limit (Swiggy MCP) | ₹1,000 per cart, one account, one restaurant | Swiggy MCP, as documented |
| Solo delivery price in sample windows | ₹45 | Ours, illustrative |
| Delivery cost of one solo trip | ₹45 | Ours |
| Rider pay | ₹20 per pickup, ₹15 per drop, ₹4 per item | Ours |
| Floor runner reward, late credit | ₹15, ₹25 per member | Ours |
| Pickup grace before the bag moves on | 5 minutes, no fee | Ours |
| Minimum pool, window length | 3 students, 15 minutes | Ours |
| Mess trigger | average 2.5 or lower from at least 2 students | Ours |
| Food per student on the Economics page | ₹250 | Ours |
| Platform fee | ₹17.58 | Swiggy's published fee incl. GST, March 2026 |
| Take rate | 26.1% | Swiggy's reported company-wide food delivery figure, Q2 FY27 |

The last two describe all of Swiggy, not this product. Sources: platform fee ₹17.58 incl. GST from 24 Mar 2026 ([Business Today](https://www.businesstoday.in/technology/story/swiggy-hikes-platform-fee-to-rs-1758-per-order-follows-zomatos-recent-increase-522031-2026-03-24), [ThePrint](https://theprint.in/economy/after-zomato-swiggy-hikes-platform-fee-by-17-pc-to-rs-17-58-per-order/2887549)); take rate "over 26%" from the Q2 FY27 earnings call ([Sovrenn summary](https://www.sovrenn.com/knowledge/swiggy-q2-fy27-concall-25-to-30-food-marketplace-growth-outlook)). Q2 FY27 food delivery revenue ₹2,338 cr on ₹10,054 cr GOV ([Inc42](https://inc42.com/buzz/swiggy-q2-loss-narrows-16-yoy-to-₹922-cr-revenue-jumps-36/)) works out to about 23%, so say "about a quarter of order value" if asked, and check the shareholder letter before quoting 26.1%.

### Is the optimiser real?

Yes. At the last restaurant's cutoff the backend sends every order (one per student per restaurant) to the Python service at `POST /assign-pools`. It runs Google OR-Tools capacitated routing over the restaurant stops: fewest rider runs first, then least distance, with a 12-order bag, a 20-minute food-age limit and a detour limit between pickups. It then back-schedules each kitchen's cook start so food is ready when the rider arrives. If the service is down, the backend uses its own bag-packing estimate and the window shows that solver instead of `OR_TOOLS`. Rider runs, pickups, rider pay and the money panel after cutoff all come from this plan; fees were locked earlier from the estimate, and Swiggy absorbs any difference.

Measured on the seeded KL University restaurants and riders, 11 Dec 2026 (the random rows are two of eight random windows):

| Window | Orders | No pooling | OR-Tools | Greedy packer |
|---|---|---|---|---|
| Demo window (6 biryani + 4 tiffins) | 10 | 10 trips, 22.1 km | 1 run, 2 pickups, 2.7 km | 1 run, 2.7 km |
| 100-person window (40/30/20/10) | 100 | 100 trips, 217 km | 9 runs, 10 pickups, 48.7 km | 9 runs, 46.3 km |
| Random window, 5 restaurants | 31 | 31 trips, 61 km | **4 runs**, 16.3 km | 5 runs, 17.5 km |
| Random window, 2 restaurants | 23 | 23 trips, 29 km | **2 runs**, 3.8 km | 3 runs, 5.8 km |

`optimizer/tests/test_pool_benchmark.py` checks this on every test run: over 12 random windows OR-Tools never needed more runs than the greedy packer and saved a run in some; no bag went over 12 and no food waited over 20 minutes. In the running app the 100-person window plans 9 runs and 10 pickups, so the delivery cost falls from the ₹690 estimate to ₹620 and Swiggy's delivery surplus rises from ₹1,465 to ₹1,505. Distances are straight-line × 1.28 for roads, not a maps API.

**UPI:** QR codes use the placeholder `demo-host@invalid`, so no money can move. To show a real ID, set `HUDDLE_HOST_VPA` and `HUDDLE_HOST_NAME` to the host's own, with their consent, and keep it out of the public video.

## 10. Connecting a real Swiggy account

1. Open **Swiggy MCP** and sign in.
2. On Group Chat, choose a saved address under **Deliver new windows to**.
3. Open a new window by typing `anyone up for biryani at 9?`. It is badged **Live Swiggy MCP** only if Swiggy returned restaurants; otherwise it says **Sample data** and shows the reason.
4. Add items, then **Get real solo prices**. For each person this fills your Swiggy cart, reads delivery charge and total, and empties the cart. It stops if your cart already has items.

**Tested with a real Swiggy account on 11 Dec 2026.** Sign-in, saved addresses, restaurant search, menus, a live window and real cart prices all worked. Example from that run, Hotel Subani near the test address:

| Student | Dish | Swiggy delivery | Swiggy to-pay alone | Solo fee (delivery + ₹17.58) | Pooled fee |
|---|---|---|---|---|---|
| Rohith | Chicken Fry ₹295 | ₹25 | ₹354 | ₹42.58 | ₹23 |
| Mobina | Chicken Fry ₹295 | ₹25 | ₹354 | ₹42.58 | ₹23 |
| Sneha | Kichidi ₹140 | ₹35 | ₹202 | ₹52.58 | ₹27 |

The cart was empty before and after, and no order was placed. Things to know before recording:

- **Sign in within 10 minutes.** Swiggy's sign-in page expires after 10 minutes ("Invalid consent session"). Click **Connect Swiggy** again for a fresh one.
- **Sign in after every backend restart.** The token is kept only in the backend's memory. It lasts about 5 days otherwise.
- **Your cart must be empty**, or pricing stops. Pricing fills your cart for a moment and then empties it.
- Dishes with a **size choice** cannot be priced yet. Dishes with optional add-ons are priced plain.
- Sponsored "(Ad)" listings are put last, so a window's main restaurant is an organic result.
- **Approximate map:** live search gives distance but no coordinates, so live restaurants sit on the map at the right distance in an estimated direction. The rider routes for live windows are approximate, and the window says so.
- Hide your address and phone number in the recording.

## 11. Before you submit

The [official site](https://www.foodforthoughtchallenge.in/), read on 8 Dec 2026, gives 22 Dec 2026 for submission and marks it subject to confirmation. The Internshala listing says **15 Dec**. Check the date, or finish by the 15th.

The prototype video script is in [video/SCRIPT.md](video/SCRIPT.md).

- [ ] Confirm the team is registered (the official site says registration closed on 7 Dec).
- [ ] Business case: a PDF of up to 5 slides covering Campus Insight, Proposed Solution, User Journey & Experience, Business Impact and Execution Plan.
- [ ] Primary research is mandatory. Survey hostel students: how often they skip mess dinner, order alone, and would wait for a window. Put the real numbers and what they changed in the deck.
- [ ] Video: submit an accessible link. No length limit is stated. Do not post it publicly: that needs Swiggy's approval.
- [ ] Find out which campus rule you are designing for, and say that KL University does not allow outside delivery.
- [x] Run the live Swiggy path once (done 11 Dec 2026, see section 10). In the video, say which windows are live and which are sample data.
- [ ] Decide: is a ₹25 late credit affordable? Is the 60/40 saving split right? Should payment be verified rather than host-confirmed?
- [ ] Check the borrowed-ideas figures on the first page against their sources.
- [ ] Make the deck and the "FFT 2.0" document describe the same idea as this prototype.
- [ ] Record, then watch once with sound to check every number you say is on screen.

## Not built

WhatsApp or Telegram bot, payment verification, real order placement (deliberately out), more than one hostel group, daily reset of ratings (use Reset), and a real-time clock: each window has a simulated clock you move with **+5 min** and **Skip to …**.

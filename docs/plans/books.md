# Books: design

Status: built for 2.1.0 on 2026-12-22. The large model is a smaller four-bit file than the one first measured. It answers about ten times sooner on the same computer and finds as much; its numbers are in `books-search/README.md` and `finalq.py`.

What was built is smaller than this plan, and `docs/ARCHITECTURE.md` describes it. The owner types the title: there is no reading of the cover and no author. Words are matched in memory, without an SQLite index, over the title and both answers. There are no feeling chips and no matched sentence: a result is the book itself. Best is 202 MB with its word list. After choosing another model, words answer until everything has been read again, and the old model stays until the owner removes it. All accuracy numbers come from made-up reflections and questions, some about made-up books and some about real titles, on a computer.

## What it is

An optional shelf inside Rosit. Photograph a book's cover or a page, say what it said and what you felt, and find it later by title, by words, or by a feeling. It never mixes with ordinary memories.

## The main choice

The clever work happens once, when a book memory is saved. Search only finds and shows what the owner said. It never writes an answer.

- An answer written by a small model can be wrong. The owner's own sentence and photo cannot be invented.
- Search stays quick on an old phone, because the slow part is already done.
- It works without a language model, a server or an account.

## Saving

1. **Photo.** At least one: cover or page. ML Kit text recognition reads it on the phone and suggests the title and author. The owner confirms or corrects them.
2. **Talk.** Rosit asks two short questions, one at a time: *What did it say?* and *What did you feel?* Either can be typed. The two answers are stored apart, so the structure comes from the questions, not from a model guessing.
3. **Save first.** The entry is stored before anything below starts. If later work fails, it is retried and the entry is still found by words.
4. **Notes, in the background.** The text is cut into passages of one to three sentences. Each gets a meaning vector (384 or 768 numbers, one byte each) and up to three feelings from a fixed list. Feelings show as chips. A chip the owner changes always wins.

## Finding

One search box inside Books runs two searches together:

| Search | Finds | Promise |
|---|---|---|
| Words (SQLite full text) | title, author, page text, what was said | An exact word is always found |
| Meaning (vectors) | "felt alone but hopeful" | Best effort, close matches only |

Results are merged by rank. Each one shows the photo, the book and the exact sentence that matched, then opens that entry. If nothing is close enough, it says so and offers the feelings instead. It never fills the page with weak matches.

No graph database. Book, entry, passage and feeling are ordinary linked tables. "Feels like this one" is the nearest passages from other books.

## Three models, one suggested for the phone

The owner asked for this on 2026-12-22. Rosit reads the phone and suggests one. A dropdown lets the owner choose either of the others.

| Name shown | Model | Download | Suggested when |
|---|---|---|---|
| Light | all-MiniLM-L6-v2, int8, Apache-2.0, English | 23.0 MB | under 6 GB memory, or Android calls it a low-memory phone |
| Balanced | multilingual-e5-small, int8, MIT, many languages | 118.3 MB plus its word list | 6 GB or more |
| Best | EmbeddingGemma 300M, Gemma terms, many languages | 183.8 MB | 8 GB or more and a recent performance class |

- **What is read:** total memory, the low-memory flag, Android's media performance class, processor type and free space. It is read on the phone and sent nowhere.
- **If unsure, suggest the smaller one.** Many phones report no performance class. The memory limits above are starting guesses, to be corrected by the speed test.
- **Check after downloading:** Rosit times a few made-up sentences. If the phone is too slow, it offers the smaller model. It does not switch by itself.
- **The dropdown** shows each model's size, languages and "Suggested for this phone". One without enough free space is shown but cannot be chosen, with the reason.
- **Language matters too.** Light understands English only. If the phone's language is not English, suggest Balanced where it fits.
- **Changing model:** vectors from different models cannot be compared, so each one records its model. The new set is built in the background from the saved text while the old one keeps working, then they swap. The old model is deleted only after that. No book memory is touched.
- Nothing downloads without a tap, and the file's checksum is verified. Word search and feeling chips work with no model at all.

EmbeddingGemma's published speed is 200 ms per text on a Galaxy S26 Ultra. None of the three has been measured on an old phone. Even at 768 numbers per passage, 5,000 passages take about 4 MB, so they can be compared directly without an index.

## Kept apart

Books get their own tables, not a type column on `memories`. A type column would need a filter in every existing query, and one missed filter would leak a book into Home, the calendar, a bucket or the nightly call. The change only adds tables, through a migration. Encrypted backup and restore must include them.

## Way in

- Settings has **Books**, off by default. Turning it off hides the shelf and deletes nothing.
- When on, swiping the bottom bar from right to left moves it aside and a round book button appears beside it. Swiping back hides it.
- Screen readers get "Open Books" as a named action on the bar, so the swipe is never the only way.
- Inside, the view is a shelf of covers, not a calendar.

## Proof before the screens

Build the search first and test all three models with 60 made-up reflections and 60 questions, including "not sad", mixed feelings, and questions with no right answer.

- Exact title or word: found every time.
- Feeling or meaning: the right entry in the first three at least 9 times in 10.
- No right answer: says nothing is close at least 9 times in 10.
- On a phone about three years old: results within 300 ms.

A larger model stays in the list only if it finds more than the smaller one. If meaning search misses these with every model, ship words and feeling chips, and leave meaning search out.

## Order

1. Search test above, no screens.
2. Tables, migration, backup.
3. Saving: photo, title, two questions.
4. Shelf, search and entry screens.
5. Setting and the swipe.

## Safety net and motion (owner's words, 2026-12-22)

- Searching must work with no model at all: before a download, while the index is being built, or if a model fails. Plain logic then finds exact words, word beginnings, small spelling mistakes, and the feelings, title and author chosen when saving. The screen looks the same; it only says "Searching by words" when meaning search is not ready.
- Word results appear first, at once. Meaning results join them without moving what the finger is already on.
- One small animation while searching: results rise a few pixels and fade in, one after another. No glow, particles, shimmer or spinner. With reduced motion they simply appear.

## Search accuracy (measured 2026-12-22 on a computer, not yet on a phone)

Owner's targets for "the right book is in the first three": small 85%, medium 90%, large 95%.

All test data is made up, and an AI wrote it: 60 invented books with one hard question each (practice), 50 real books with reflections written the way people talk (real, 100 questions), and 50 more questions about those books, written before any score on them was seen (fresh). Nobody's real reflections or searches were used.

| Right book in the first three | Small | Medium | Large | Target met? |
|---|---|---|---|---|
| Real, fair estimate | 89% (worst split 81) | 92% (worst 87) | 94.6% (worst 87) | small and medium yes, large just short |
| Real, the fixed formula | 91% | 93% | 96% | yes, but see below |
| Practice, the fixed formula | 83% | 85% | 92% | no, all three miss |
| Fresh, scored once | 98% | 98% | 96% | yes, but an easy set |
| Right book first, real / fresh | 71% / 94% | 74% / 96% | 82% / 94% | |
| Tamil and Tanglish (8 questions) | 25% | 38% | 75% | no target; weak |
| "Nothing close" said when no book is right (old / fresh) | 57% / 50% | 63% / 50% | 66% / 55% | no, the plan asks 90% |

- **Fair estimate:** weights chosen on half the books, scored on the other half, 100 times. It is the number to believe, and even it is a little kind, because the ingredients were picked while looking at these questions.
- **Fixed formula on real:** the weights below were chosen with these questions in view, so this is optimistic.
- **Fresh is easy.** Those questions reuse the books' own words so often that plain word matching alone gets 92%. It shows nothing broke on new wording. It does not show 98% accuracy.
- **Medium is barely better than small** in English. Its gain comes partly from the themes list and partly from a second model.

### Words only, no model

| Test | Right book in the first three |
|---|---|
| Exact title (110 books) | 100% |
| Title typed halfway ("atom hab") | 99% |
| Title with one letter wrong | 99% (fails mostly on very short titles) |
| A question in other words | 45% real, 15% practice, 92% fresh |

An earlier version of this page said 78% for questions. That was a counting mistake: books with no matching word tied and were counted as found.

Rules: lowercase words, skip a short list of common words. A word matches exactly (1.0), as a beginning of 3 letters or more (0.8), by the same first 5 letters (0.7), or with one letter wrong, missing, added or swapped (0.6). A title match counts 3 times a match in the text. Rarer words count more. A query that is the title, or a run of its words, always goes first. This rule also sits above meaning search.

### The fixed formula

Each score is a cosine between the question and one saved book.

- **Preparing a vector:** make it length 1, subtract a fixed average vector shipped with the app, make it length 1 again. The average comes from the 60 invented books, so results do not depend on how many books the owner has.
- **The question** is embedded twice, as typed and as "a book about ...", and the two are averaged.
- **whole:** one vector for "title. said. felt".
- **pieces:** said and felt are each cut into 10-word windows, a new one every 5 words. The score is the best window.
- **words:** every telling word of the saved text keeps its own vector (taken from the whole pass). For each telling word of the question, take its closest saved word, then average those.
- **themes:** 105 life themes with shipped vectors. A book keeps its likeness to each theme (negatives become 0). The question keeps only themes more than one standard deviation above its own average. The score is the cosine between the two lists.

| Tier | Score |
|---|---|
| Small (MiniLM) | whole + 1.5 x words |
| Medium (MiniLM and e5) | MiniLM whole + MiniLM words + 0.4 x MiniLM themes + e5 pieces + e5 words |
| Large (EmbeddingGemma) | whole + pieces |

**Medium needs both models:** 23.0 MB for MiniLM plus 118.3 MB for e5. e5 alone reaches only about 85% on the real questions. The model table above should say so if this formula is kept.

Say "nothing close" when the best book is under: MiniLM whole 0.19 (small and medium), or whole + pieces 0.42 (large). These keep 94 to 96% of right answers on the old questions.

Prompts: MiniLM none; e5 "query: " and "passage: "; EmbeddingGemma "task: search result | query: " and "title: none | text: ".

### Cost

Counted for a short reflection (about 33 spoken words). Pieces grow with length.

| Tier | Model passes per save | Per search | Stored per entry, one byte per number |
|---|---|---|---|
| Small | 1 | 2 | about 7 KB |
| Medium | about 6 | 4 | about 15 KB |
| Large | about 5 | 2 | about 4 KB |

Storing one byte per number did not change any score.

### Still to check

- Speed on a phone. On this computer MiniLM and e5 take about 5 ms per text. EmbeddingGemma takes 0.35 to 0.7 s, always on 512 tokens, so large will probably miss the 300 ms goal on an old phone.
- Long reflections. Only short ones were tested, and MiniLM and e5 were cut off at 256 tokens.
- Real reflections and real searches, and libraries larger than 60 books. The "nothing close" numbers will get worse as a library grows.

## Good enough for the first version

The owner accepted this accuracy for version one on 2026-12-22, large at 94.6% included. Ship it and improve it over time. Keep the question sets in `books-search/` and score every later model or formula on them before it replaces this one. First things to improve: Tamil and Tanglish, "nothing close", and speed on old phones.

## How long a search takes

Measured on a laptop (Core Ultra 9 185H, 3 threads, while other work was running): two passes for one question take 2.7 ms (small), 9.6 ms (medium, both models) and 792 ms (large), typical values. Comparing with 1,000 saved entries adds about 3 ms. Run `latency.py`.

Phones are estimates, not measurements. Geekbench 6 on browser.geekbench.com puts a Galaxy A54 at about a third of a Galaxy S25 Ultra and a Snapdragon 680 at about a sixth. Google's own figure for the large model on an S25 Ultra processor is 169 ms a pass at 512 tokens and 66 ms at 256. Two passes: flagship 0.34 s, middle about 1.1 s, old about 2 s or more; with the 256 version about 0.13, 0.42 and 0.8 s. Use the 256 version for questions if its vectors match. Offer large as the suggestion only on fast phones, and time the real phone after the download.

# Toy Bot

A talking AI toy for kids, as an Android app. A child picks an activity with a big picture button, holds one
big button, talks, and hears a short, gentle answer. Every activity is a **seed**: a small data-only JSON package
that must be **signed**, **pinned in a lock file**, **trusted by the parent** and **right for the child's age**
before the toy will run it.

- Push-to-talk with Android `SpeechRecognizer` (on-device only by default) and `TextToSpeech`.
- 10 kid-safe seeds, ages 3–10.
- A parent area behind a PIN: AI key, seeds, child's age, daily time limit, and today's topics.
- On-device privacy and safety filters on both what the child says and what the AI says back.
- No ads, analytics, purchases, links or accounts. No audio is stored.

> Status: early prototype (v0.1.0, debug build). It is not a certified children's product. See
> [Privacy, safety and COPPA](#privacy-safety-and-coppa).

## Seeds

| Seed | Ages | What it does |
|---|---|---|
| 📖 Story Time (`story-time`) | 3–8 | Short, gentle made-up stories the child helps steer |
| 🔢 Counting Fun (`counting`) | 3–7 | Counting games and tiny number puzzles |
| 🐝 Spelling Bee (`spelling`) | 5–10 | Easy spelling practice |
| 🦁 Animal Facts (`animal-facts`) | 3–10 | True, gentle animal facts |
| ❓ Why? Why? Why? (`why-questions`) | 4–10 | Simple true answers to why-questions |
| 🌙 Bedtime Wind-Down (`bedtime`) | 3–8 | Calm, sleepy talk and a breathing game |
| 🎵 Rhyme Time (`rhymes`) | 3–8 | Rhyming games and silly little poems |
| 🔺 Colors and Shapes (`colors-shapes`) | 3–6 | I-spy style color and shape games |
| ↔️ Opposites Game (`opposites`) | 3–7 | Find the opposite |
| 😄 Silly Jokes (`silly-jokes`) | 4–10 | Kind, kid-friendly jokes and riddles |

Seeds live in [`android/app/src/main/assets/seeds/`](android/app/src/main/assets/seeds/). Format:

```json
{
  "id": "counting",
  "version": "1.0.0",
  "title": "Counting Fun",
  "icon": "🔢",
  "description": "Counting games and tiny number puzzles.",
  "category": "numbers",
  "age_range": {"min": 3, "max": 7},
  "instructions": ["..."],
  "tags": ["math", "numbers"],
  "triggers": ["count", "how many"],
  "required_permissions": ["voice.input", "voice.output", "llm.chat"],
  "inputs": [{"name": "child_text", "description": "..."}],
  "signature": {"algorithm": "ed25519", "public_key": "...", "value": "..."}
}
```

## How a seed gets in

On every load, each seed must pass all of these or it is refused (the parent area lists refused seeds and why):

1. **Signature**: Ed25519 over `"toy-bot-seed-v1\0" + canonical JSON` of the seed without its `signature`
   (keys sorted, no whitespace, UTF-8, integers only).
2. **Trusted signer**: the signing key's fingerprint must be in the parent's trust list.
3. **Lock pin**: `seeds.lock.json` pins each seed's sha256 (of the whole canonical seed), version and signer.
   A re-signed or swapped seed that isn't in the lock is refused.
4. **Permissions, deny by default**: only `voice.input`, `voice.output` and `llm.chat`. Anything else
   (camera, location, purchases, network fetches, …) makes the seed un-loadable. There is no way to grant more.
5. **Safety scan**: refuses prompt-injection ("ignore previous instructions", "you are now", …), links, emails,
   hidden or direction-changing characters, encoded blobs, oversized text, asking the child for personal details,
   purchases or money, and keeping secrets from grown-ups.
6. **Field checks**: valid id and version, `age_range` within 2–12 with min ≤ max.

Then the kid screen shows only seeds that the parent **enabled** and whose `age_range` contains the child's age.

## Signing keys: please re-sign with your own key

The bundled seeds are signed with a **throwaway CI test key** (fingerprint `ed25519:5eb0395f511f606c`). It is not a personal key,
and its private half is not in this repo. Before giving the toy to a child, make your own key and re-sign:

```bash
pip install cryptography
python3 tools/sign_seeds.py keygen ~/toy-bot-keys/seed-signing.key      # mode 0600; never commit it
python3 tools/sign_seeds.py sign --key ~/toy-bot-keys/seed-signing.key --name "My family key"
python3 tools/sign_seeds.py check
```

`sign` rewrites every seed's signature, `seeds.lock.json` and `trusted_keys.json`. Rebuild the APK afterwards.
To add a seed, drop a new `*.seed.json` in the seeds folder and run `sign` again. Keep the private key offline;
anyone with it can sign seeds your toy will accept.

## Parent setup

1. Install the APK and open **Toy Bot**. Allow the microphone.
2. Tap **Grown-ups** and create a 4–8 digit PIN.
3. Set the child's age and a daily play limit (default 30 minutes; 0 = no limit).
4. Paste an API key for an OpenAI-compatible endpoint. Default: `https://api.x.ai/v1`, model
   `grok-4.20-0309-non-reasoning`. The key is kept in EncryptedSharedPreferences on the phone.
5. Check the trusted signer, tap **Turn on everything for this age** (or pick seeds one by one), then **Save**.
6. Hand it over: the child picks a picture, holds the orange button, and talks.

Leaving the parent area locks it again. Five wrong PINs lock it for a minute. For a locked-down toy, use Android's
**app pinning** (Settings → Security → App pinning) so the child can't leave the app.

## Privacy, safety and COPPA

What the app does:

- **What leaves the phone**: only the text of each turn (the seed-based system prompt, the child's words after the
  privacy filter, and up to 3 recent turns) goes to the one HTTPS endpoint the parent set. Nothing else: no
  analytics, crash reporting, ads, accounts or tracking SDKs. HTTPS only; cleartext is blocked.
- **Audio**: the app never records or stores audio. Speech recognition is done by Android's speech service.
  With **On-device speech recognition only** (the default), the app uses the on-device recognizer (Android 13+
  where the phone supports it) and refuses to fall back to a cloud recognizer. If you turn that off, the phone's
  default speech service is used, and that may send audio to its provider (often Google) under that provider's terms.
- **Child input filter** (on the phone, before sending): blocks names ("my name is…"), addresses, schools and
  teachers, phone numbers, emails, birthdays, passwords, photos/camera talk and links. A blocked turn is not sent
  and not logged; the toy says it's private info instead.
- **AI output filter** (on the phone, before speaking): blocks violence, scary content, adult content and bad words,
  links and app/website mentions, buying/money/"ask your parents to buy", requests for personal details, secrets
  from grown-ups and invitations to meet. Blocked replies are replaced with a gentle canned line. The filter is
  deliberately strict, so it sometimes blocks harmless things (for example "dinosaurs died out").
- **Today's topics**: activity name, time and a 60-character snippet of the already filtered words, kept only on
  the phone in encrypted storage, reset daily, with a **Clear topics** button.
- **Backups off**: app data is excluded from cloud backup and device transfer.

**COPPA** (the US Children's Online Privacy Protection Act) covers online services that collect personal
information from children under 13. Be honest about the gaps here:

- The app itself collects nothing and has no server. But each turn's text goes to the AI provider the parent picks,
  under the parent's own API account. Whether that provider may process children's data, and how it keeps it,
  depends on its terms. Many general AI APIs say they are not for use by children under 13 or require a parent
  or developer to take responsibility. Read your provider's terms before using this with a child.
- The input filter reduces, but cannot guarantee to stop, a child saying personal information in other words.
- Anyone who distributes this app to other families (for example in an app store) would be an operator under COPPA
  and need verifiable parental consent, a privacy notice and data-retention rules, plus app-store family-policy
  review. This project has **not** been reviewed or certified by anyone (no COPPA safe-harbor program, no
  kidSAFE/PRIVO, no Google Play Families approval). Get legal advice before distributing it.
- Filters are keyword heuristics, not a guarantee. A grown-up should be nearby, especially at first.

## Build

```bash
cd android
./gradlew testDebugUnitTest lintDebug assembleDebug
# APK: android/app/build/outputs/apk/debug/app-debug.apk
```

JDK 17, Android SDK 35, min SDK 26 (Android 8.0). CI builds the debug APK and runs the unit tests on every PR.

## Layout

- `android/app/src/main/java/.../core/`: pure Kotlin logic, unit-tested on the JVM: canonical JSON, Ed25519
  verify, lock file, seed loader, scanner, permissions, age filter, input/output filters, prompt builder, LLM client.
- `MainActivity.kt`: kid mode. `ParentActivity.kt`: PIN-protected parent area. `Store.kt`: encrypted settings.
- `tools/sign_seeds.py`: key generation, signing, lock file, check.

The seed format follows the idea of UASP-style signed seeds, but this is a separate, small, MIT-licensed
implementation written for this app.

## License

MIT. See [LICENSE](LICENSE).

# Proposal: would a backend or AI help Alfaaz?

This is a proposal for discussion. Nothing in it is built, and it changes no code.

## The problem worth solving

Lyrics are often listed under a Latin spelling while the player reports the title in Arabic or Urdu script.
The matcher added in #54 bridges some of this, but it can only compare results that a search returns.

On 16 December 2026 I searched LRCLIB for 14 Arabic and Urdu songs, once in each script. The native-script
search returned no synced lyrics for any of the six Urdu songs, or for some of the Arabic ones. The Latin
search found synced results for all six Urdu songs. The native spellings were my own drafts and have not been
checked against what a player reports, so treat this as a lead to measure rather than a result.

## Options

| Option | What it could add | Cost | What it changes |
|---|---|---|---|
| Android's built-in transliteration | Search again with a Latin spelling | Free | Nothing new is sent anywhere except one more LRCLIB search |
| AI romanisation | A better guess at the common Latin spelling | Free on device, paid per call in the cloud | New data flows, see below |
| Supabase | Share hand-picked results between users | Free tier, paid above it | A backend to run, and users' picks leave the phone |
| Vercel | A public page of matching results | Free tier, paid above it | Nothing in the app |
| Publishing to LRCLIB | Let users give missing lyrics back | Free | The app would send lyrics, not only searches |

### 1. Android's built-in transliteration

[`Transliterator`](https://developer.android.com/guide/topics/resources/internationalization) converts text
between scripts with no new dependency and no model download. It exists from Android 10 (API 29), and the app
supports Android 8, so older phones would keep today's behaviour.

The open question is quality. Arabic and Urdu are usually written without short vowels, so the output may not
resemble the spellings LRCLIB uses, such as "Pasoori". This is untested. The lyrics eval can measure it.

### 2. AI romanisation

A language model can guess the spelling people actually use, which is where it would beat a fixed rule.

- **On the phone (Gemini Nano through ML Kit):** works only on
  [supported devices](https://developers.google.com/ml-kit/genai), and ML Kit
  [sends usage and diagnostic data to Google](https://developers.google.com/ml-kit/android-data-disclosure).
  The [Prompt API does not work with an unlocked bootloader](https://developers.google.com/ml-kit/genai/prompt/android/get-started).
  Arabic and Urdu support has not been checked.
- **In the cloud (for example behind a Vercel function):** works on every phone, and the API key stays on the
  server. Song titles would go to a server we run and to a model provider, and cloud models are normally charged per call.

### 3. Supabase

When someone fixes a wrong match with **Search lyrics**, only their phone remembers it. A shared table of
picks would help the next person with the same song. It would need an opt-in, protection against bad entries
and someone to look after it. Free projects are [paused after a week of low activity](https://supabase.com/pricing).

### 4. Vercel

It could host a page showing how often the eval finds the right lyrics, and how that changes per release.
GitHub Pages can already do this from this repository, so Vercel adds little unless a cloud function is needed.

### 5. Publishing to LRCLIB

LRCLIB has a [publish endpoint](https://lrclib.net/docs#publish-a-new-lyrics) that needs no account, only a
proof-of-work token. It is marked experimental. It gives community corrections without any server of ours, but
it covers missing or bad lyrics, not the script problem, and it raises the question of who has the right to
upload a song's words.

## Constraints

- The README promises no accounts and no analytics, and says which data is sent and where. Options 2, 3 and 5
  would change that section.
- F-Droid [does not accept proprietary analytics or Google Play Services](https://f-droid.org/en/docs/Inclusion_Policy/).
  A separate build flavour is its suggested way to keep such features out of the main build.
- ML Kit's on-device translation [may not be used in apps for cars](https://developers.google.com/ml-kit/language/translation/translation-terms)
  without Google's permission. That rules out translating lyrics for the Android Auto card that way.
- A server of ours calling LRCLIB would share
  [one app-wide rate limit](https://lrclib.net/docs#implementation-requirements-rate-limiting) across all
  users. Today each phone has its own.

## Recommendation

1. Add Arabic and Urdu cases to the lyrics eval, with titles exactly as players report them.
2. Try option 1 and keep it only if the eval improves without new wrong matches.
3. Look at AI or a backend again only if the numbers still show a gap, and then as an opt-in build flavour.

# Proposal: lyrics across scripts, and whether a backend or AI would help

This is the plan for the [v0.11.0 milestone](https://github.com/MZainKh/alfaaz/milestone/3), "Lyrics across
scripts". It runs in four phases. Each phase has an issue, and a later phase starts only when the one before it
has numbers to show.

## The problem

Players often report a song's title in Arabic or Urdu script while LRCLIB lists its lyrics under a Latin
spelling. The matcher from #54 bridges some of this, but it can only compare the results a search returns. If
the search in the player's script finds nothing, there is nothing to compare.

On 16 December 2026 I searched LRCLIB for 14 Arabic and Urdu songs, once in each script. The native-script
search returned no synced lyrics for any of the six Urdu songs, or for some of the Arabic ones. The Latin
search found synced results for all six Urdu songs. The native spellings were my own drafts, not titles as a
player reports them, so this is a lead to measure rather than a result. Phase 1 measures it properly.

## Rules for the whole milestone

- No server of ours in v0.11.0.
- No lyric text is sent anywhere.
- Publishing to LRCLIB is out of scope.
- Any cloud AI stays out of the main build and the F-Droid build.

## Phase 1: measure (#81)

Add Arabic and Urdu cases to the replay eval from #78, in `app/src/test/resources/lyrics-eval/`, with titles
and artists exactly as YouTube, YouTube Music and Spotify report them. Like `recordings.json`, the cases hold
names, lengths and the synced or plain flags only, never lyric text. A native reader checks each script's
titles before the baseline is recorded.

The pull request reports a baseline for each script. This phase changes no app code, so it can start before
the v0.10.0 release candidate.

## Phase 2: Android's transliteration (#82)

On Android 10 (API 29) and up,
[`android.icu.text.Transliterator`](https://developer.android.com/reference/android/icu/text/Transliterator)
turns an Arabic or Urdu title into Latin letters, with no new dependency and no model download. The client
uses that spelling for one extra LRCLIB search, and a result still has to pass the existing consonant and
artist check. The transliteration sits behind a small interface, so the matcher stays testable on the JVM.
Android 8 and 9 keep today's behaviour.

The open question is quality. Arabic and Urdu are usually written without short vowels, so the output may not
look like the spellings LRCLIB uses, such as "Pasoori". We keep the change only if the eval finds more synced
lyrics with no new wrong matches, and the pull request shows the numbers before and after. This phase starts
after v0.10.0 ships.

## Phases 3 and 4: research only

Nothing in these phases is built until phase 2's numbers are in. Anything that comes of them is opt-in and
lives in its own build flavour.

### Phase 3: AI romanisation (#83)

A language model can guess the spelling people actually use, which is where it could beat a fixed rule.

- **On the phone, with Gemini Nano through ML Kit.** It works only on
  [supported devices](https://developers.google.com/ml-kit/genai), and ML Kit
  [sends usage and diagnostic data to Google](https://developers.google.com/ml-kit/android-data-disclosure).
  The [Prompt API does not work with an unlocked bootloader](https://developers.google.com/ml-kit/genai/prompt/android/get-started).
  Arabic and Urdu support has not been checked.
- **In the cloud.** It works on every phone, but song titles would go to a model provider, and cloud models
  are normally charged per call. Under the rules above, this could never be part of the main or F-Droid build.

### Phase 4: sharing picks through Supabase (#84)

When someone fixes a wrong match with **Search lyrics**, only their phone remembers it. A shared table of
picks would help the next person with the same song. It would need an opt-in, protection against bad entries
and someone to look after it, and free Supabase projects are
[paused after a week of low activity](https://supabase.com/pricing). The research should also cover how the
README's privacy section would change and what it would cost past the free tier.

## Constraints behind the rules

- The README promises no accounts and no analytics, and says which data is sent and where. Phases 3 and 4
  would change that section.
- F-Droid [does not accept proprietary analytics or Google Play Services](https://f-droid.org/en/docs/Inclusion_Policy/).
  A separate build flavour is its suggested way to keep such features out of the main build.
- ML Kit's on-device translation [may not be used in apps for cars](https://developers.google.com/ml-kit/language/translation/translation-terms)
  without Google's permission. That rules out translating lyrics that way for the Android Auto card.
- A server of ours calling LRCLIB would share
  [one app-wide rate limit](https://lrclib.net/docs#implementation-requirements-rate-limiting) across all
  users. Today each phone has its own.

## Left out of this plan

- **Publishing to LRCLIB.** LRCLIB has an experimental
  [publish endpoint](https://lrclib.net/docs#publish-a-new-lyrics) that needs only a proof-of-work token. It
  would help with missing or bad lyrics, not with the script problem, and it raises the question of who has
  the right to upload a song's words.
- **Vercel.** A page of eval results per release can be built with GitHub Pages from this repository, and a
  cloud function would break the rule against a server of ours.

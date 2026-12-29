# Voices

`names.txt` holds the children's names the app can call by itself: spellings in English letters,
then Hindi, then Telugu. Each was spoken once and checked for length, gaps and loudness.

| What | Voice |
| --- | --- |
| Hindi lines and names, and names when the app is in English | Kokoro 82M, `hf_alpha` and `hf_beta` |
| Telugu lines and names, English lines | svara TTS v1, "Telugu (Female)" and "English (Female)" |

A name that is not in the list is called by a parent's own recording, or by the phone's voice.
`python pack.py FROM ASSETS` trims the recordings, brings them to one loudness and puts them in the app.

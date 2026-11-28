# Credits and licenses

Salah's own code, icon and design are licensed under the [GNU GPL v3](LICENSE). The data and media bundled with it come from these sources, under their own licenses.

## Quran text

- **Source:** [Tanzil Project](https://tanzil.net), Uthmani text, version 1.1
- **License:** Creative Commons Attribution 3.0. Tanzil's terms ask that the text is shared verbatim, that Tanzil is credited with a link to tanzil.net, and that their notice travels with the text.
- **How it's used:** stored unchanged in `app/src/main/assets/quran.db`, with Tanzil's full notice in that file's `license` table. `tools/build_data.py` downloads and rebuilds it.

## English translation

- **Source:** Mohammed Marmaduke William Pickthall, *The Meaning of the Glorious Koran* (1930), text from [Tanzil](https://tanzil.net/trans/)
- **License:** public domain (published 1930; the translator died in 1936)

## Surah names, juz and ayah counts

- **Source:** [Tanzil Quran metadata](https://tanzil.net/docs/quran_metadata)
- **License:** Creative Commons Attribution

## Du'as on the block screen

Whole ayahs of the Quran that are du'as, taken verbatim from the Tanzil text with Pickthall's translation. The list of ayahs is in `tools/build_data.py`.

## Quiz on the block screen

Written for this project. GPL v3, like the code.

## Quran font

- **Font:** [Amiri Quran](https://github.com/aliftype/amiri) by Khaled Hosny and the Amiri Quran Project Authors
- **License:** SIL Open Font License 1.1, see [LICENSES/OFL-1.1-AmiriQuran.txt](LICENSES/OFL-1.1-AmiriQuran.txt)
- **File:** `app/src/main/res/font/amiri_quran.ttf`, unchanged

## Adhan recordings

All three are from Wikimedia Commons under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). Each was converted to mono Ogg Vorbis and loudness-normalized so it plays clearly on a phone speaker. The modified recordings in `app/src/main/res/raw/` are shared under the same CC BY-SA 4.0 license.

| File | Original | Author |
|---|---|---|
| `adhan_azeez.ogg` | [The Adhan - Muslim Call to Prayer - Aaqib Azeez](https://commons.wikimedia.org/wiki/File:The_Adhan_-_Muslim_Call_to_Prayer_-_Aaqib_Azeez.mp3) | Aaqib Azeez, uploaded by Atcovi |
| `adhan_ramadan.ogg` | [Athan during Ramadan 2](https://commons.wikimedia.org/wiki/File:Athan_during_Ramadan_2.wav) | daSupremo |
| `adhan_casablanca.ogg` | [Llamada a oración Mezquita Hassan II](https://commons.wikimedia.org/wiki/File:Llamada_a_oraci%C3%B3n_Mezquita_Hassan_II.wav) | Fraguando |

## Recitation audio

Ayah-by-ayah recitations are streamed from [everyayah.com](https://everyayah.com) while you listen. None are bundled.

## Prayer time calculation

The calculation is written for this project from the standard astronomical formulas. The method parameters (twilight angles and minute adjustments) match those used by the [adhan](https://github.com/batoulapps/adhan-java) library (MIT).

## Icons

[Material Icons](https://fonts.google.com/icons) by Google, Apache License 2.0, through Jetpack Compose.
